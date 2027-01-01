package org.hibernate.orm.test.ops;

import java.util.Set;

import org.hibernate.Hibernate;
import org.hibernate.cfg.AvailableSettings;
import org.hibernate.testing.orm.junit.DomainModel;
import org.hibernate.testing.orm.junit.Jira;
import org.hibernate.testing.orm.junit.ServiceRegistry;
import org.hibernate.testing.orm.junit.SessionFactory;
import org.hibernate.testing.orm.junit.SessionFactoryScope;
import org.hibernate.testing.orm.junit.Setting;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static java.util.stream.Collectors.toSet;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Jira("https://hibernate.atlassian.net/browse/HHH-9239")
@DomainModel(
		annotatedClasses = { Hoarder.class, Item.class, Category.class, SubItem.class, SubCategory.class },
		xmlMappings = "org/hibernate/orm/test/ops/HoarderOrphanDelete.xml"
)
@SessionFactory
@ServiceRegistry(settings = @Setting(name = AvailableSettings.MERGE_ENTITY_COPY_OBSERVER, value = "allow"))
class NestedCopyOrphanTest {
	@AfterEach
	void clear(SessionFactoryScope scope) {
		scope.dropData();
	}

	@Test
	void bothRemoveSameChild(SessionFactoryScope scope) {
		check( scope, true );
	}

	@Test
	void uninitializedRoot(SessionFactoryScope scope) {
		check( scope, false );
	}

	private void check(SessionFactoryScope scope, boolean editBoth) {
		final var original = new Category();
		original.setName( "root" );
		final var kept = new SubCategory();
		kept.setName( "kept" );
		final var removed = new SubCategory();
		removed.setName( "removed" );
		original.getSubCategories().add( kept );
		original.getSubCategories().add( removed );
		scope.inTransaction( session -> session.persist( original ) );

		final var root = scope.fromTransaction( session -> {
			final var category = session.find( Category.class, original.getId() );
			if ( editBoth ) {
				Hibernate.initialize( category.getSubCategories() );
			}
			return category;
		} );
		final var nested = scope.fromTransaction( session -> {
			final var category = session.find( Category.class, root.getId() );
			Hibernate.initialize( category.getSubCategories() );
			return category;
		} );
		final var item = new Item();
		item.setName( "example" );
		item.setCategory( nested );
		root.setExampleItem( item );
		final var expected = Set.of( kept.getId() );
		if ( editBoth ) {
			assertTrue( root.getSubCategories().remove( removed ) );
			assertEquals( expected, ids( root ) );
		}
		else {
			assertFalse( Hibernate.isInitialized( root.getSubCategories() ) );
		}
		assertTrue( nested.getSubCategories().remove( removed ) );
		assertEquals( expected, ids( nested ) );
		scope.inTransaction( session -> {
			final var merged = session.merge( root );
			assertEquals( expected, ids( merged ) );
		} );
		scope.inTransaction( session -> {
			final var reloaded = session.find( Category.class, root.getId() );
			assertEquals( expected, ids( reloaded ) );
			assertNotNull( session.find( SubCategory.class, kept.getId() ) );
			assertNull( session.find( SubCategory.class, removed.getId() ) );
		} );
	}

	private static Set<Long> ids(Category category) {
		return category.getSubCategories().stream().map( SubCategory::getId ).collect( toSet() );
	}
}
