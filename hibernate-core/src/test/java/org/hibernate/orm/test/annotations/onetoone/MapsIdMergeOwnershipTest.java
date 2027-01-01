package org.hibernate.orm.test.annotations.onetoone;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;

import org.hibernate.annotations.GenericGenerator;
import org.hibernate.annotations.Parameter;

import org.hibernate.testing.orm.junit.DomainModel;
import org.hibernate.testing.orm.junit.JiraKey;
import org.hibernate.testing.orm.junit.SessionFactory;
import org.hibernate.testing.orm.junit.SessionFactoryScope;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;

@JiraKey("HHH-13063")
class MapsIdMergeOwnershipTest {
	@Test
	@DomainModel(annotatedClasses = { InverseMapsIdParent.class, InverseMapsIdChild.class })
	@SessionFactory
	void inverseMapsId(SessionFactoryScope scope) {
		scope.inTransaction( session -> session.persist( new InverseMapsIdParent( 500L ) ) );
		scope.inTransaction( session -> {
			final var parent = session.find( InverseMapsIdParent.class, 500L );
			final var child = new InverseMapsIdChild();
			child.parent = parent;
			child.description = "merged";
			parent.child = child;
			session.merge( parent );
			session.flush();
			session.clear();
			final var reloaded = session.find( InverseMapsIdParent.class, 500L );
			assertNotNull( reloaded.child );
			assertEquals( 500L, reloaded.child.id );
			assertSame( reloaded, reloaded.child.parent );
			assertEquals( "merged", reloaded.child.description );
		} );
	}

	@Entity(name = "InverseMapsIdParent")
	static class InverseMapsIdParent {
		@Id Long id;

		@OneToOne(cascade = CascadeType.ALL)
		@JoinColumn(name = "parent_id")
		InverseMapsIdChild child;

		InverseMapsIdParent() {
		}

		InverseMapsIdParent(Long id) {
			this.id = id;
		}
	}

	@Entity(name = "InverseMapsIdChild")
	static class InverseMapsIdChild {
		@Id
		@Column(name = "parent_id")
		@GeneratedValue(generator = "InverseMapsIdGenerator")
		@GenericGenerator(name = "InverseMapsIdGenerator", strategy = "foreign",
				parameters = @Parameter(name = "property", value = "parent"))
		Long id;

		@OneToOne(mappedBy = "child")
		@MapsId("parent_id")
		InverseMapsIdParent parent;

		String description;
	}

	@Test
	@DomainModel(annotatedClasses = { InverseGeneratorParent.class, InverseGeneratorChild.class })
	@SessionFactory
	void inverseGenerator(SessionFactoryScope scope) {
		scope.inTransaction( session -> session.persist( new InverseGeneratorParent( 500L ) ) );
		scope.inTransaction( session -> {
			final var parent = session.find( InverseGeneratorParent.class, 500L );
			final var child = new InverseGeneratorChild();
			child.parent = parent;
			child.description = "merged";
			parent.child = child;
			session.merge( parent );
			session.flush();
			session.clear();
			final var reloaded = session.find( InverseGeneratorParent.class, 500L );
			assertNotNull( reloaded.child );
			assertEquals( 500L, reloaded.child.id );
			assertSame( reloaded, reloaded.child.parent );
			assertEquals( "merged", reloaded.child.description );
		} );
	}

	@Entity(name = "InverseGeneratorParent")
	static class InverseGeneratorParent {
		@Id Long id;

		@OneToOne(cascade = CascadeType.ALL)
		@JoinColumn(name = "parent_id")
		InverseGeneratorChild child;

		InverseGeneratorParent() {
		}

		InverseGeneratorParent(Long id) {
			this.id = id;
		}
	}

	@Entity(name = "InverseGeneratorChild")
	static class InverseGeneratorChild {
		@Id
		@Column(name = "parent_id")
		@GeneratedValue(generator = "InverseGeneratorGenerator")
		@GenericGenerator(name = "InverseGeneratorGenerator", strategy = "foreign",
				parameters = @Parameter(name = "property", value = "parent"))
		Long id;

		@OneToOne(mappedBy = "child")
		InverseGeneratorParent parent;

		String description;
	}

	@Test
	@DomainModel(annotatedClasses = { OwningMapsIdParent.class, OwningMapsIdChild.class })
	@SessionFactory
	void owningMapsId(SessionFactoryScope scope) {
		scope.inTransaction( session -> session.persist( new OwningMapsIdParent( 500L ) ) );
		scope.inTransaction( session -> {
			final var parent = session.find( OwningMapsIdParent.class, 500L );
			final var child = new OwningMapsIdChild();
			child.parent = parent;
			child.description = "merged";
			parent.child = child;
			session.merge( parent );
			session.flush();
			session.clear();
			final var reloaded = session.find( OwningMapsIdParent.class, 500L );
			assertNotNull( reloaded.child );
			assertEquals( 500L, reloaded.child.id );
			assertSame( reloaded, reloaded.child.parent );
			assertEquals( "merged", reloaded.child.description );
		} );
	}

	@Entity(name = "OwningMapsIdParent")
	static class OwningMapsIdParent {
		@Id Long id;

		@OneToOne(mappedBy = "parent", cascade = CascadeType.ALL)
		OwningMapsIdChild child;

		OwningMapsIdParent() {
		}

		OwningMapsIdParent(Long id) {
			this.id = id;
		}
	}

	@Entity(name = "OwningMapsIdChild")
	static class OwningMapsIdChild {
		@Id
		@Column(name = "parent_id")
		Long id;

		@OneToOne
		@MapsId
		@JoinColumn(name = "parent_id")
		OwningMapsIdParent parent;

		String description;
	}
}
