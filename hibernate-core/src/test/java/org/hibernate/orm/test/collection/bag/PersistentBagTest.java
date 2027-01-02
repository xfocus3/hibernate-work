package org.hibernate.orm.test.collection.bag;

import org.hibernate.Hibernate;
import org.hibernate.collection.spi.PersistentBag;
import org.hibernate.testing.orm.junit.DomainModel;
import org.hibernate.testing.orm.junit.Jira;
import org.hibernate.testing.orm.junit.SessionFactory;
import org.hibernate.testing.orm.junit.SessionFactoryScope;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests related to operations on a PersistentBag.
 *
 * @author Steve Ebersole
 */
@SuppressWarnings("JUnitMalformedDeclaration")
@DomainModel(xmlMappings = "org/hibernate/orm/test/collection/bag/Mappings.xml")
@SessionFactory(useCollectingStatementObserver = true)
public class PersistentBagTest {

	@Test
	public void testWriteMethodDirtying(SessionFactoryScope scope) {
		BagOwner parent = new BagOwner( "root" );
		BagOwner child = new BagOwner( "c1" );
		parent.getChildren().add( child );
		child.setParent( parent );
		BagOwner otherChild = new BagOwner( "c2" );

		scope.inTransaction(
				session -> {
					session.persist( parent );
					session.flush();
					// at this point, the list on parent has now been replaced with a PersistentBag...
					PersistentBag children = (PersistentBag) parent.getChildren();

					assertFalse( children.remove( otherChild ) );
					assertFalse( children.isDirty() );

					ArrayList otherCollection = new ArrayList();
					otherCollection.add( child );
					assertFalse( children.retainAll( otherCollection ) );
					assertFalse( children.isDirty() );

					otherCollection = new ArrayList();
					otherCollection.add( otherChild );
					assertFalse( children.removeAll( otherCollection ) );
					assertFalse( children.isDirty() );

					children.clear();
					session.remove( child );
					assertTrue( children.isDirty() );

					session.flush();

					children.clear();
					assertFalse( children.isDirty() );

					session.remove( parent );
				}
		);
	}

	@Test
	public void testMergePersistentEntityWithNewOneToManyElements(SessionFactoryScope scope) {
		Long orderId = scope.fromTransaction(
				session -> {
					Order order = new Order();

					session.persist( order );
					session.flush();
					return order.getId();
				}
		);


		scope.inTransaction(
				session -> {
					Order order = session.get( Order.class, orderId );
					Item item1 = new Item();
					item1.setName( "i1" );
					Item item2 = new Item();
					item2.setName( "i2" );
					order.addItem( item1 );
					order.addItem( item2 );
					order = session.merge( order );
				}
		);
	}

	@Test
	@Jira("https://hibernate.atlassian.net/browse/HHH-20349")
	void readAfterQueuedClear(SessionFactoryScope scope) {
		persistParent( scope );
		scope.inTransaction( session -> {
			final var children = session.find( BagOwner.class, "parent" ).getChildren();
			final var observer = scope.getCollectingStatementObserver();
			observer.clear();
			children.clear();
			assertFalse( Hibernate.isInitialized( children ) );
			assertFalse( children.iterator().hasNext() );
			observer.assertQueries().isEmpty();
		} );
	}

	@Test
	@Jira("https://hibernate.atlassian.net/browse/HHH-20349")
	void addAfterQueuedClear(SessionFactoryScope scope) {
		persistParent( scope );
		scope.inTransaction( session -> {
			final var parent = session.find( BagOwner.class, "parent" );
			final var children = parent.getChildren();
			final var added = new BagOwner( "new" );
			added.setParent( parent );
			final var observer = scope.getCollectingStatementObserver();
			observer.clear();
			children.clear();
			children.add( added );
			assertFalse( Hibernate.isInitialized( children ) );
			assertEquals( 1, children.size() );
			assertSame( added, children.get( 0 ) );
			observer.assertQueries().isEmpty();
		} );
	}

	@Test
	void queuedAddPreservesExistingChildren(SessionFactoryScope scope) {
		persistParent( scope );
		scope.inTransaction( session -> {
			final var parent = session.find( BagOwner.class, "parent" );
			final var added = new BagOwner( "new" );
			added.setParent( parent );
			parent.getChildren().add( added );
			assertFalse( Hibernate.isInitialized( parent.getChildren() ) );
			assertEquals( 2, parent.getChildren().size() );
		} );
	}

	@Test
	void clearWithOrphanRemoval(SessionFactoryScope scope) {
		final var order = new Order();
		order.addItem( new Item() );
		scope.inTransaction( session -> session.persist( order ) );
		final var itemId = order.getItems().get( 0 ).getId();
		scope.inTransaction( session -> session.find( Order.class, order.getId() ).getItems().clear() );
		scope.inTransaction( session -> assertNull( session.find( Item.class, itemId ) ) );
	}

	@Test
	void queuedClearRetainsOriginalSnapshot(SessionFactoryScope scope) {
		persistParent( scope );
		scope.inTransaction( session -> {
			final var children = (PersistentBag<?>) session.find( BagOwner.class, "parent" ).getChildren();
			children.clear();
			assertFalse( Hibernate.isInitialized( children ) );
			assertFalse( children.iterator().hasNext() );
			final var snapshot = (java.util.List<?>) children.getStoredSnapshot();
			assertEquals( 1, snapshot.size() );
			assertEquals( "old", ( (BagOwner) snapshot.get( 0 ) ).getName() );
		} );
		// Clearing only the inverse side did not remove the owning foreign key.
		scope.inTransaction( session -> {
			final var children = session.find( BagOwner.class, "parent" ).getChildren();
			assertEquals( 1, children.size() );
			assertEquals( "old", ( (BagOwner) children.get( 0 ) ).getName() );
		} );
	}

	private static void persistParent(SessionFactoryScope scope) {
		final var parent = new BagOwner( "parent" );
		final var child = new BagOwner( "old" );
		parent.getChildren().add( child );
		child.setParent( parent );
		scope.inTransaction( session -> session.persist( parent ) );
	}

	@AfterEach
	void dropTestData(SessionFactoryScope factoryScope) {
		factoryScope.dropData();
	}
}
