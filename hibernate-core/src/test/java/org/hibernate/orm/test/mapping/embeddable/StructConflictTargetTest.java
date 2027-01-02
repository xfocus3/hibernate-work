package org.hibernate.orm.test.mapping.embeddable;

import org.hibernate.annotations.Struct;
import org.hibernate.dialect.PostgreSQLDialect;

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
import jakarta.persistence.UniqueConstraint;

import static org.junit.jupiter.api.Assertions.assertEquals;

@JiraKey("HHH-20756")
@RequiresDialect(PostgreSQLDialect.class)
@DomainModel(annotatedClasses = StructConflictTargetTest.Item.class)
@SessionFactory
class StructConflictTargetTest {
	@Test
	void conflictOnCity(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			session.createNativeMutationQuery(
					"create unique index item_city on struct_item (((addr).city))"
			).executeUpdate();
			final String insert = "insert into Item (id, addr.city, addr.zipCode) values ";
			assertEquals( 1, session.createMutationQuery(
					insert + "(1, 'NYC', '10001') on conflict (id) do nothing"
			).executeUpdate() );
			assertEquals( 0, session.createMutationQuery(
					insert + "(2, 'NYC', '10001') on conflict (addr) do nothing"
			).executeUpdate() );
			assertEquals( 0, session.createNativeMutationQuery(
					"insert into struct_item (id, addr.city, addr.zipCode) values (3, 'NYC', '10002')"
							+ " on conflict (((addr).city)) do nothing"
			).executeUpdate() );
			assertEquals( 0, session.createMutationQuery(
					insert + "(4, 'NYC', '10002') on conflict (addr.city) do nothing"
			).executeUpdate() );
			assertEquals( 1, session.createMutationQuery(
					insert + "(5, 'Paris', '75001') on conflict (addr.city) do nothing"
			).executeUpdate() );
		} );
	}

	@Entity(name = "Item")
	@Table(name = "struct_item", uniqueConstraints = @UniqueConstraint(columnNames = "addr"))
	static class Item {
		@Id
		Integer id;
		@Embedded
		Address addr;
	}

	@Embeddable
	@Struct(name = "item_address")
	static class Address {
		String city;
		String zipCode;
	}
}
