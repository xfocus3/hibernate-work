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
import jakarta.persistence.EntityNotFoundException;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

@DomainModel(annotatedClasses = { DetachedSetSnapshotTest.Parent.class, DetachedSetSnapshotTest.Child.class })
@SessionFactory
@Jira("https://hibernate.atlassian.net/browse/HHH-19994")
class DetachedSetSnapshotTest {
	@ParameterizedTest
	@ValueSource(booleans = { false, true })
	void deletedChildOnlyInSnapshot(boolean bulkDelete, SessionFactoryScope scope) {
		final Parent parent = detachedParent( scope );
		scope.inTransaction( session -> {
			if ( bulkDelete ) {
				final var builder = session.getCriteriaBuilder();
				final var deletion = builder.createCriteriaDelete( Child.class );
				final var child = deletion.from( Child.class );
				deletion.where( builder.equal( child.get( "id" ), 1L ) );
				assertThat( session.createMutationQuery( deletion ).executeUpdate() ).isEqualTo( 1 );
			}
			else {
				session.remove( session.find( Child.class, 1L ) );
			}
		} );

		assertThat( parent.children.removeIf( child -> child.id == 1L ) ).isTrue();
		scope.inTransaction( session -> session.merge( parent ) );

		scope.inTransaction( session -> {
			assertThat( session.find( Child.class, 1L ) ).isNull();
			final Parent reloaded = session.find( Parent.class, 1L );
			assertThat( reloaded.children ).singleElement().satisfies( child -> {
				assertThat( child.id ).isEqualTo( 2L );
				assertThat( child.parent ).isSameAs( reloaded );
			} );
		} );
	}

	@Test
	void deletedChildStillInSet(SessionFactoryScope scope) {
		final Parent parent = detachedParent( scope );
		scope.inTransaction( session -> session.remove( session.find( Child.class, 1L ) ) );

		assertThrows( EntityNotFoundException.class, () ->
				scope.inTransaction( session -> session.merge( parent ) ) );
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
			}
		} );
		return scope.fromTransaction( session -> {
			final Parent parent = session.find( Parent.class, 1L );
			Hibernate.initialize( parent.children );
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
