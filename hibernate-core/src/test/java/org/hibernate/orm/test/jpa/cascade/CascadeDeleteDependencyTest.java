package org.hibernate.orm.test.jpa.cascade;

import java.util.HashSet;
import java.util.Set;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;

import org.hibernate.Hibernate;
import org.hibernate.testing.orm.junit.DomainModel;
import org.hibernate.testing.orm.junit.Jira;
import org.hibernate.testing.orm.junit.SessionFactory;
import org.hibernate.testing.orm.junit.SessionFactoryScope;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DomainModel(annotatedClasses = {
		CascadeDeleteDependencyTest.Directory.class,
		CascadeDeleteDependencyTest.Person.class,
		CascadeDeleteDependencyTest.Suspension.class
})
@SessionFactory
@Jira("https://hibernate.atlassian.net/browse/HHH-4134")
class CascadeDeleteDependencyTest {
	@AfterEach
	void cleanup(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			session.createMutationQuery( "delete from DirectorySuspension" ).executeUpdate();
			session.createMutationQuery( "delete from DirectoryPerson" ).executeUpdate();
			session.createMutationQuery( "delete from PeopleDirectory" ).executeUpdate();
		} );
	}

	@Test
	void cascadeBothCollections(SessionFactoryScope scope) {
		persistDirectory( scope, true );
		removeDirectory( scope, true );
	}

	@Test
	void cascadeWithExistingProxy(SessionFactoryScope scope) {
		persistDirectory( scope, true );
		scope.inTransaction( session -> {
			final var person = session.getReference( Person.class, 1L );
			assertThat( Hibernate.isInitialized( person ) ).isFalse();
			final var directory = session.find( Directory.class, 1L );
			assertThat( directory.suspended.iterator().next().person ).isSameAs( person );
			session.remove( directory );
			session.flush();
			session.clear();
			assertThat( session.find( Person.class, 1L ) ).isNull();
			assertThat( session.find( Suspension.class, 1L ) ).isNull();
		} );
	}

	@Test
	void noDependentRow(SessionFactoryScope scope) {
		persistDirectory( scope, false );
		removeDirectory( scope, false );
	}

	@Test
	void removeDependentFirst(SessionFactoryScope scope) {
		persistDirectory( scope, true );
		scope.inTransaction( session -> {
			final var suspension = session.find( Suspension.class, 1L );
			suspension.directory.suspended.remove( suspension );
			session.remove( suspension );
		} );
		removeDirectory( scope, false );
	}

	private void persistDirectory(SessionFactoryScope scope, boolean withSuspension) {
		scope.inTransaction( session -> {
			final var directory = new Directory();
			directory.id = 1L;
			final var person = new Person();
			person.id = 1L;
			person.directory = directory;
			directory.people.add( person );
			if ( withSuspension ) {
				final var suspension = new Suspension();
				suspension.id = 1L;
				suspension.directory = directory;
				suspension.person = person;
				directory.suspended.add( suspension );
			}
			session.persist( directory );
		} );
	}

	private void removeDirectory(SessionFactoryScope scope, boolean withSuspension) {
		scope.inTransaction( session -> {
			final var directory = session.find( Directory.class, 1L );
			assertThat( directory.people ).hasSize( 1 );
			assertThat( directory.suspended ).hasSize( withSuspension ? 1 : 0 );
			if ( withSuspension ) {
				assertThat( directory.suspended.iterator().next().person ).isSameAs( directory.people.iterator().next() );
			}
			session.remove( directory );
			session.flush();
			session.clear();
			assertThat( session.find( Directory.class, 1L ) ).isNull();
			assertThat( session.find( Person.class, 1L ) ).isNull();
			assertThat( session.find( Suspension.class, 1L ) ).isNull();
		} );
	}

	@Entity(name = "PeopleDirectory")
	static class Directory {
		@Id
		Long id;
		@OneToMany(mappedBy = "directory", cascade = CascadeType.ALL, fetch = FetchType.EAGER)
		Set<Person> people = new HashSet<>();
		@OneToMany(mappedBy = "directory", cascade = CascadeType.ALL, fetch = FetchType.EAGER)
		Set<Suspension> suspended = new HashSet<>();
	}

	@Entity(name = "DirectoryPerson")
	static class Person {
		@Id
		Long id;
		@ManyToOne
		@JoinColumn(nullable = false, updatable = false)
		Directory directory;
	}

	@Entity(name = "DirectorySuspension")
	static class Suspension {
		@Id
		Long id;
		@ManyToOne
		@JoinColumn(nullable = false, updatable = false)
		Directory directory;
		@OneToOne
		@JoinColumn(nullable = false)
		Person person;
	}
}
