package org.hibernate.orm.test.mapping.embeddable;

import java.util.List;

import org.hibernate.StatelessSession;
import org.hibernate.annotations.Struct;
import org.hibernate.dialect.PostgreSQLDialect;

import org.hibernate.testing.jdbc.SharedDriverManagerTypeCacheClearingIntegrator;
import org.hibernate.testing.orm.junit.BootstrapServiceRegistry;
import org.hibernate.testing.orm.junit.DomainModel;
import org.hibernate.testing.orm.junit.JiraKey;
import org.hibernate.testing.orm.junit.RequiresDialect;
import org.hibernate.testing.orm.junit.SessionFactory;
import org.hibernate.testing.orm.junit.SessionFactoryScope;
import org.junit.jupiter.api.Test;

import jakarta.persistence.Embeddable;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import static org.junit.jupiter.api.Assertions.assertEquals;

@JiraKey("HHH-20754")
@RequiresDialect(PostgreSQLDialect.class)
@BootstrapServiceRegistry(integrators = SharedDriverManagerTypeCacheClearingIntegrator.class)
@DomainModel(annotatedClasses = StructUpsertTest.Item.class)
@SessionFactory
class StructUpsertTest {
	@Test
	void upsert(SessionFactoryScope scope) {
		scope.inStatelessTransaction( session -> {
			session.insert( new Item( 1, "NYC", "10001" ) );
			checkAddress( session, 1, "NYC", "10001" );
			session.update( new Item( 1, "Paris", "75001" ) );
			checkAddress( session, 1, "Paris", "75001" );
			session.upsert( new Item( 1, "Berlin", "10115" ) );
			checkAddress( session, 1, "Berlin", "10115" );
			session.upsert( new Item( 2, "Rome", "00100" ) );
			checkAddress( session, 2, "Rome", "00100" );
		} );
	}

	@Test
	void upsertMultiple(SessionFactoryScope scope) {
		scope.inStatelessTransaction( session -> {
			session.insert( new Item( 3, "NYC", "10001" ) );
			session.upsertMultiple( List.of( new Item( 3, "Paris", "75001" ), new Item( 4, "Rome", "00100" ) ) );
			checkAddress( session, 3, "Paris", "75001" );
			checkAddress( session, 4, "Rome", "00100" );
		} );
	}

	private static void checkAddress(StatelessSession session, int id, String city, String zipCode) {
		final var address = session.get( Item.class, id ).address;
		assertEquals( city, address.city );
		assertEquals( zipCode, address.zipCode );
	}

	@Entity(name = "Item")
	@Table(name = "upsert_item")
	static class Item {
		@Id
		Integer id;
		@Embedded
		Address address;

		Item() {
		}

		Item(int id, String city, String zipCode) {
			this.id = id;
			address = new Address();
			address.city = city;
			address.zipCode = zipCode;
		}
	}

	@Embeddable
	@Struct(name = "upsert_address")
	static class Address {
		String city;
		String zipCode;
	}
}
