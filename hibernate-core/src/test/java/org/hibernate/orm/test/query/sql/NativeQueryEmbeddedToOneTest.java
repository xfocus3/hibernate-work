package org.hibernate.orm.test.query.sql;

import java.util.List;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import org.hibernate.testing.orm.junit.DomainModel;
import org.hibernate.testing.orm.junit.JiraKey;
import org.hibernate.testing.orm.junit.SessionFactory;
import org.hibernate.testing.orm.junit.SessionFactoryScope;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

@JiraKey("HHH-19304")
@DomainModel(annotatedClasses = {
		NativeQueryEmbeddedToOneTest.Person.class, NativeQueryEmbeddedToOneTest.Country.class
})
@SessionFactory
class NativeQueryEmbeddedToOneTest {
	@BeforeEach
	void setUp(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			var country = new Country();
			country.code = "MA";
			country.name = "Morocco";
			session.persist( country );
			session.persist( new Person( 1, "First", country ) );
			session.persist( new Person( 2, "Second", null ) );
		} );
	}

	@AfterEach
	void tearDown(SessionFactoryScope scope) {
		scope.getSessionFactory().getSchemaManager().truncate();
	}

	@Test
	void resultClassWithAlias(SessionFactoryScope scope) {
		scope.inTransaction( session -> check( session.createNativeQuery(
				"select {p.*} from native_person p order by p.id", Person.class, "p"
		).list() ) );
	}

	@Test
	void plainSelection(SessionFactoryScope scope) {
		scope.inTransaction( session -> check( session.createNativeQuery(
				"select p.* from native_person p order by p.id", Person.class
		).list() ) );
	}

	@Test
	void aliasInjection(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			var query = session.createNativeQuery( "select {p.*} from native_person p order by p.id", Person.class );
			query.addEntity( "p", Person.class );
			check( query.list() );
		} );
	}

	private static void check(List<Person> people) {
		assertEquals( 2, people.size() );
		assertEquals( "First", people.get( 0 ).address.street );
		assertEquals( "MA", people.get( 0 ).address.country.code );
		assertEquals( "Morocco", people.get( 0 ).address.country.name );
		assertEquals( "Second", people.get( 1 ).address.street );
		assertNull( people.get( 1 ).address.country );
	}

	@Entity(name = "Person")
	@Table(name = "native_person")
	static class Person {
		@Id int id;
		@Embedded Address address;

		Person() {
		}

		Person(int id, String street, Country country) {
			this.id = id;
			address = new Address();
			address.street = street;
			address.country = country;
		}
	}

	@Embeddable
	static class Address {
		@ManyToOne @JoinColumn(name = "address_country") Country country;
		@Column(name = "address_street") String street;
	}

	@Entity(name = "Country")
	@Table(name = "native_country")
	static class Country {
		@Id String code;
		String name;
	}
}
