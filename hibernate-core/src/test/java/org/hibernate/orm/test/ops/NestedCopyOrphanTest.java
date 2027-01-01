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
	void singleCopy(SessionFactoryScope scope) {
		check( scope, false, false, false );
	}

	@Test
	void changedRoot(SessionFactoryScope scope) {
		check( scope, true, false, false );
	}

	@Test
	void changedNestedInMemory(SessionFactoryScope scope) {
		check( scope, true, true, true );
	}

	@Test
	void changedNestedAfterReload(SessionFactoryScope scope) {
		check( scope, true, true, false );
	}

	private void check(SessionFactoryScope scope, boolean duplicate, boolean editNested, boolean inMemory) {
		final var root = new Category();
		root.setName( "root" );
		final var kept = new SubCategory();
		kept.setName( "kept" );
		final var removed = new SubCategory();
		removed.setName( "removed" );
		root.getSubCategories().add( kept );
		root.getSubCategories().add( removed );
		scope.inTransaction( session -> session.persist( root ) );

		final var nested = scope.fromTransaction( session -> {
			final var category = session.find( Category.class, root.getId() );
			Hibernate.initialize( category.getSubCategories() );
			return category;
		} );
		if ( duplicate ) {
			final var item = new Item();
			item.setName( "example" );
			item.setCategory( nested );
			root.setExampleItem( item );
		}
		final var changed = editNested ? nested : root;
		assertTrue( changed.getSubCategories().remove( removed ) );
		final var expected = Set.of( kept.getId() );
		assertEquals( expected, ids( changed ) );
		scope.inTransaction( session -> {
			final var merged = session.merge( root );
			if ( inMemory ) {
				assertEquals( expected, ids( merged ) );
			}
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
