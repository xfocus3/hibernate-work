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
			// Omit the aggregate from the insert list to isolate the conflict target.
			session.createNativeMutationQuery(
					"alter table struct_item alter column addr set default row('NYC', '10001')::item_address"
			).executeUpdate();
			assertEquals( 1, session.createMutationQuery(
					"insert into Item (id) values (1) on conflict (id) do nothing"
			).executeUpdate() );
			assertEquals( 0, session.createMutationQuery(
					"insert into Item (id) values (2) on conflict (addr) do nothing"
			).executeUpdate() );
			session.createNativeMutationQuery(
					"alter table struct_item alter column addr set default row('NYC', '10002')::item_address"
			).executeUpdate();
			assertEquals( 0, session.createNativeMutationQuery(
					"insert into struct_item (id) values (3) on conflict (((addr).city)) do nothing"
			).executeUpdate() );
			assertEquals( 0, session.createMutationQuery(
					"insert into Item (id) values (4) on conflict (addr.city) do nothing"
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
