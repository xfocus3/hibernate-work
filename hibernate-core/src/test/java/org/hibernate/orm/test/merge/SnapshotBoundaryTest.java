package org.hibernate.orm.test.merge;

import java.util.HashSet;
import java.util.Set;

import org.hibernate.Hibernate;
import org.hibernate.testing.orm.junit.DomainModel;
import org.hibernate.testing.orm.junit.Jira;
import org.hibernate.testing.orm.junit.SessionFactory;
import org.hibernate.testing.orm.junit.SessionFactoryScope;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;

import static org.assertj.core.api.Assertions.assertThat;

@DomainModel(annotatedClasses = { SnapshotBoundaryTest.Parent.class, SnapshotBoundaryTest.Child.class, SnapshotBoundaryTest.Dependent.class })
@SessionFactory
@Jira("https://hibernate.atlassian.net/browse/HHH-19994")
class SnapshotBoundaryTest {
	@Test
	void clearAfterBulkDelete(SessionFactoryScope scope) {
		final Parent parent = detachedParent( scope );
		scope.inTransaction( s -> assertThat( s.createMutationQuery( "delete from SnapshotChild where id=1" )
				.executeUpdate() ).isOne() );
		parent.children.clear();
		scope.inTransaction( s -> s.merge( parent ) );
		scope.inTransaction( s -> {
			final Parent actual = s.find( Parent.class, 1L );
			assertThat( actual.children ).singleElement().satisfies( child -> {
				assertThat( child.id ).isEqualTo( 2L );
				assertThat( child.parent ).isSameAs( actual );
			} );
		} );
	}

	@ParameterizedTest
	@ValueSource(booleans = { false, true })
	void detectNetChange(boolean reinsertSameId, SessionFactoryScope scope) {
		final Parent parent = detachedParent( scope );
		parent.children.removeIf( child -> child.id == 1L );
		if ( reinsertSameId ) {
			final Child replacement = new Child();
			replacement.id = 1L;
			replacement.parent = parent;
			parent.children.add( replacement );
		}
		scope.inTransaction( s -> {
			final Parent merged = s.merge( parent );
			final var children = (org.hibernate.collection.spi.PersistentCollection<?>) merged.children;
			assertThat( children.isDirty() ).isEqualTo( !reinsertSameId );
		} );
		scope.inTransaction( s -> {
			final Parent loaded = s.find( Parent.class, 1L );
			assertThat( loaded.children ).hasSize( 2 );
			assertThat( loaded.version ).isEqualTo( parent.version );
		} );
	}

	@Test
	void genuineOrphan(SessionFactoryScope scope) {
		final Parent parent = detachedParent( scope );
		assertThat( parent.dependents.removeIf( child -> child.id == 1L ) ).isTrue();
		scope.inTransaction( s -> s.merge( parent ) );
		scope.inTransaction( s -> {
			assertThat( s.find( Dependent.class, 1L ) ).isNull();
			assertThat( s.find( Dependent.class, 2L ).guardian.id ).isEqualTo( 1L );
		} );
	}

	@Entity(name = "Dependent")
	static class Dependent {
		@Id
		long id;

		@ManyToOne
		Parent guardian;
	}

	private Parent detachedParent(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final Parent parent = new Parent();
			parent.id = 1L;
			session.persist( parent );
			for ( long id = 1; id <= 2; id++ ) {
				final Child child = new Child();
				child.id = id;
				child.parent = parent;
				session.persist( child );
				final Dependent dependent = new Dependent();
				dependent.id = id;
				dependent.guardian = parent;
				session.persist( dependent );
			}
		} );
		return scope.fromTransaction( session -> {
			final Parent parent = session.find( Parent.class, 1L );
			Hibernate.initialize( parent.children );
			Hibernate.initialize( parent.dependents );
			assertThat( parent.children ).hasSize( 2 );
			return parent;
		} );
	}

	@AfterEach
	void cleanup(SessionFactoryScope scope) {
		scope.getSessionFactory().getSchemaManager().truncate();
	}

	@Entity(name = "SnapshotParent")
	static class Parent {
		@Id
		long id;

		@jakarta.persistence.Version
		int version;

		@OneToMany(mappedBy = "guardian", orphanRemoval = true)
		Set<Dependent> dependents = new HashSet<>();

		@OneToMany(mappedBy = "parent")
		Set<Child> children = new HashSet<>();
	}

	@Entity(name = "SnapshotChild")
	static class Child {
		@Id
		long id;

		@ManyToOne
		Parent parent;
	}
}
