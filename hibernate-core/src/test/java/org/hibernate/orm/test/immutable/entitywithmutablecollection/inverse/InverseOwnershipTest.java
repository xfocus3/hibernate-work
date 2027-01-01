package org.hibernate.orm.test.immutable.entitywithmutablecollection.inverse;

import java.util.HashSet;
import java.util.Set;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Version;

import org.hibernate.annotations.OptimisticLock;
import org.hibernate.testing.orm.junit.DomainModel;
import org.hibernate.testing.orm.junit.SessionFactory;
import org.hibernate.testing.orm.junit.SessionFactoryScope;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DomainModel(annotatedClasses = { InverseOwnershipTest.Owner.class, InverseOwnershipTest.Item.class })
@SessionFactory
class InverseOwnershipTest {
	@AfterEach
	void clear(SessionFactoryScope scope) {
		scope.dropData();
	}

	@Test
	void writableChild(SessionFactoryScope scope) {
		check( scope, false, false );
	}

	@Test
	void readOnlyChild(SessionFactoryScope scope) {
		check( scope, true, false );
	}

	@Test
	void separateParentChange(SessionFactoryScope scope) {
		check( scope, true, true );
	}

	private void check(SessionFactoryScope scope, boolean readOnly, boolean editParent) {
		final var owner = new Owner();
		scope.inTransaction( session -> {
			session.persist( owner );
			session.persist( new Item() );
		} );
		final long before = owner.version;
		scope.inTransaction( session -> {
			final var current = session.find( Owner.class, 1 );
			final var item = session.find( Item.class, 2 );
			if ( readOnly ) {
				session.setReadOnly( item, true );
			}
			current.items.add( item );
			item.owner = current;
			if ( editParent ) {
				current.note = "updated";
			}
		} );
		scope.inTransaction( session -> {
			final var reloaded = session.find( Owner.class, 1 );
			assertEquals( readOnly ? 0 : 1, reloaded.items.size() );
			assertEquals( editParent ? "updated" : null, reloaded.note );
			assertEquals( readOnly && !editParent ? before : before + 1, reloaded.version );
		} );
	}

	@Entity(name = "Owner4992")
	static class Owner {
		@Id int id = 1;
		@Version long version;
		String note;
		@OneToMany(mappedBy = "owner")
		@OptimisticLock(excluded = false)
		Set<Item> items = new HashSet<>();
	}

	@Entity(name = "Item4992")
	static class Item {
		@Id int id = 2;
		@ManyToOne Owner owner;
	}
}
