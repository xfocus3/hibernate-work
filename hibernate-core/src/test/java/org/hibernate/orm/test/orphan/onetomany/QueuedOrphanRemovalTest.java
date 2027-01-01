package org.hibernate.orm.test.orphan.onetomany;

import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.PostPersist;

import org.hibernate.testing.orm.junit.DomainModel;
import org.hibernate.testing.orm.junit.JiraKey;
import org.hibernate.testing.orm.junit.SessionFactory;
import org.hibernate.testing.orm.junit.SessionFactoryScope;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static jakarta.persistence.CascadeType.PERSIST;
import static jakarta.persistence.FetchType.EAGER;
import static jakarta.persistence.FetchType.LAZY;
import static org.assertj.core.api.Assertions.assertThat;

@JiraKey("HHH-15230")
@DomainModel(annotatedClasses = { QueuedOrphanRemovalTest.Owner.class, QueuedOrphanRemovalTest.Detail.class })
@SessionFactory
class QueuedOrphanRemovalTest {
	@BeforeEach
	void reset(SessionFactoryScope scope) {
		scope.getSessionFactory().getSchemaManager().truncateMappedObjects();
	}

	@ParameterizedTest
	@CsvSource({
			"NONE,false", "NONE,true", "PARENT,false", "PARENT,true",
			"CHILD,false", "CHILD,true", "FLUSH,false", "FLUSH,true"
	})
	void removeWhileQueued(String step, boolean clearOwner, SessionFactoryScope scope) {
		checkRemoval( step, clearOwner, true, scope );
	}

	@ParameterizedTest
	@CsvSource({
			"NONE,false", "NONE,true", "PARENT,false", "PARENT,true",
			"CHILD,false", "CHILD,true", "FLUSH,false", "FLUSH,true"
	})
	void cascadeOnly(String step, boolean clearOwner, SessionFactoryScope scope) {
		checkRemoval( step, clearOwner, false, scope );
	}

	@ParameterizedTest
	@CsvSource({
			"NONE,false,false,0", "PARENT,true,false,1", "CHILD,true,true,0", "FLUSH,true,true,0"
	})
	void cascadeState(String step, boolean managed, boolean inserted, int remaining, SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final var owner = new Owner();
			session.persist( owner );
			session.flush();
			final var detail = new Detail( owner, "removed" );
			owner.details.add( detail );
			assertThat( session.contains( detail ) ).isFalse();
			switch ( step ) {
				case "NONE" -> {}
				case "PARENT" -> session.createSelectionQuery( "from OrphanOwner", Owner.class ).getResultList();
				case "CHILD" -> session.createSelectionQuery( "from OrphanDetail", Detail.class ).getResultList();
				case "FLUSH" -> session.flush();
				default -> throw new IllegalArgumentException( step );
			}
			assertThat( session.contains( detail ) ).isEqualTo( managed );
			assertThat( detail.inserted ).isEqualTo( inserted );
			owner.details.remove( detail );
			detail.owner = null;
		} );
		scope.inTransaction( session -> assertThat( session.createSelectionQuery(
				"select label from OrphanDetail", String.class ).getResultList() ).hasSize( remaining ) );
	}

	private void checkRemoval(String step, boolean clearOwner, boolean persistChild, SessionFactoryScope scope) {
		final Long ownerId = scope.fromTransaction( session -> {
			final var owner = new Owner();
			session.persist( owner );
			session.flush();
			assertThat( session.createSelectionQuery( "from OrphanOwner", Owner.class ).getResultList() )
					.containsExactly( owner );
			assertThat( owner.details ).isEmpty();

			final var removed = new Detail( owner, "removed" );
			if ( persistChild ) {
				session.persist( removed );
			}
			owner.details.add( removed );
			switch ( step ) {
				case "NONE" -> {}
				case "PARENT" -> session.createSelectionQuery( "from OrphanOwner", Owner.class ).getResultList();
				case "CHILD" -> session.createSelectionQuery( "from OrphanDetail", Detail.class ).getResultList();
				case "FLUSH" -> session.flush();
				default -> throw new IllegalArgumentException( step );
			}
			owner.details.remove( removed );
			if ( clearOwner ) {
				removed.owner = null;
			}
			final var retained = new Detail( owner, "retained" );
			session.persist( retained );
			owner.details.add( retained );
			return owner.id;
		} );
		scope.inTransaction( session -> {
			final var reloaded = session.find( Owner.class, ownerId );
			assertThat( reloaded.details ).extracting( d -> d.label ).containsExactly( "retained" );
			assertThat( session.createSelectionQuery( "select label from OrphanDetail", String.class )
					.getResultList() ).containsExactly( "retained" );
		} );
	}

	@Entity(name = "OrphanOwner")
	static class Owner {
		@Id @GeneratedValue Long id;

		@OneToMany(mappedBy = "owner", cascade = PERSIST, orphanRemoval = true, fetch = EAGER)
		List<Detail> details = new ArrayList<>();
	}

	@Entity(name = "OrphanDetail")
	static class Detail {
		@Id @GeneratedValue Long id;
		@ManyToOne(fetch = LAZY) Owner owner;
		String label;
		transient boolean inserted;

		@PostPersist
		void inserted() {
			inserted = true;
		}

		Detail() {
		}

		Detail(Owner owner, String label) {
			this.owner = owner;
			this.label = label;
		}
	}
}
