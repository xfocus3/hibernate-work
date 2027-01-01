package org.hibernate.orm.test.insertordering;

import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

import org.hibernate.action.internal.AbstractEntityInsertAction;
import org.hibernate.action.internal.ActionLogging;
import org.hibernate.engine.spi.ActionQueueLegacy;
import org.hibernate.persister.entity.EntityPersister;
import org.hibernate.type.EntityType;
import org.hibernate.type.Type;

import org.hibernate.testing.orm.junit.DomainModel;
import org.hibernate.testing.orm.junit.Jira;
import org.hibernate.testing.orm.junit.Logger;
import org.hibernate.testing.orm.junit.MessageKeyInspection;
import org.hibernate.testing.orm.junit.MessageKeyWatcher;
import org.hibernate.testing.orm.junit.ServiceRegistry;
import org.hibernate.testing.orm.junit.SessionFactory;
import org.hibernate.testing.orm.junit.SessionFactoryScope;
import org.hibernate.testing.orm.junit.Setting;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hibernate.cfg.BatchSettings.ORDER_INSERTS;
import static org.hibernate.cfg.BatchSettings.ORDER_UPDATES;
import static org.hibernate.cfg.BatchSettings.STATEMENT_BATCH_SIZE;
import static org.hibernate.cfg.FlushSettings.FLUSH_QUEUE_TYPE;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@Jira("https://hibernate.atlassian.net/browse/HHH-18573")
@ServiceRegistry(settings = {
		@Setting(name = FLUSH_QUEUE_TYPE, value = "legacy"),
		@Setting(name = ORDER_INSERTS, value = "true"),
		@Setting(name = ORDER_UPDATES, value = "true"),
		@Setting(name = STATEMENT_BATCH_SIZE, value = "40")
})
@DomainModel(annotatedClasses = LegacySameTypeInsertOrderingTest.Category.class)
@SessionFactory
@MessageKeyInspection(messageKey = "HHH90032022", logger = @Logger(loggerName = ActionLogging.NAME))
class LegacySameTypeInsertOrderingTest {
	@Test
	void persistLinkedCategories(SessionFactoryScope scope, MessageKeyWatcher warning) {
		scope.inTransaction( session -> {
			final var parent = new Category( 1L );
			parent.other = new Category( 2L );
			session.persist( parent );
			session.flush();
			session.clear();
			assertThat( session.find( Category.class, 1L ).other.id ).isEqualTo( 2L );
		} );
		assertThat( warning.wasTriggered() ).isFalse();
	}

	@Test
	void orderedChain(MessageKeyWatcher warning) {
		final var first = new Object();
		final var second = new Object();
		final var a = action( "Node", first, null );
		final var b = action( "Node", second, first );
		final var c = action( "Node", new Object(), second );
		final var items = new ArrayList<>( List.of( a, b, c ) );
		ActionQueueLegacy.InsertActionSorter.INSTANCE.sort( items );
		assertThat( items ).containsExactly( a, b, c );
		assertThat( warning.wasTriggered() ).isFalse();
	}

	@Test
	void reversedDependencyStillWarns(MessageKeyWatcher warning) {
		final var target = new Object();
		final var a = action( "Node", new Object(), target );
		final var b = action( "Node", target, null );
		final var items = new ArrayList<>( List.of( a, b ) );
		ActionQueueLegacy.InsertActionSorter.INSTANCE.sort( items );
		assertThat( items ).containsExactly( a, b );
		assertThat( warning.wasTriggered() ).isTrue();
	}

	@Test
	void cycleStillWarns(MessageKeyWatcher warning) {
		final var left = new Object();
		final var right = new Object();
		final var a = action( "Node", left, right );
		final var b = action( "Node", right, left );
		final var items = new ArrayList<>( List.of( a, b ) );
		ActionQueueLegacy.InsertActionSorter.INSTANCE.sort( items );
		assertThat( items ).containsExactly( a, b );
		assertThat( warning.wasTriggered() ).isTrue();
	}

	@Test
	void differentTypesStillReorder(MessageKeyWatcher warning) {
		final var target = new Object();
		final var a = action( "A", new Object(), target );
		final var b = action( "B", target, null );
		final var items = new ArrayList<>( List.of( a, b ) );
		ActionQueueLegacy.InsertActionSorter.INSTANCE.sort( items );
		assertThat( items ).containsExactly( b, a );
		assertThat( warning.wasTriggered() ).isFalse();
	}

	@Test
	void orderedChainWithInterleavedDependent(MessageKeyWatcher warning) {
		final var root = new Object();
		final var a = action( "Node", root, null );
		final var b = action( "Other", new Object(), root );
		final var c = action( "Node", new Object(), root );
		final var items = new ArrayList<>( List.of( a, b, c ) );
		ActionQueueLegacy.InsertActionSorter.INSTANCE.sort( items );
		assertThat( items ).containsExactly( a, c, b );
		assertThat( warning.wasTriggered() ).isFalse();
	}

	@Test
	void crossGroupCycleCannotBeBatched(MessageKeyWatcher warning) {
		final var root = new Object();
		final var middle = new Object();
		final var a = action( "Node", root, null );
		final var b = action( "Other", middle, root );
		final var c = action( "Node", new Object(), middle );
		final var items = new ArrayList<>( List.of( a, b, c ) );
		ActionQueueLegacy.InsertActionSorter.INSTANCE.sort( items );
		assertThat( items ).containsExactly( a, b, c );
		assertThat( warning.wasTriggered() ).isTrue();
	}

	@Test
	void preserveChainAfterMovingAnotherGroupFirst(MessageKeyWatcher warning) {
		final var target = new Object();
		final var child = new Object();
		final var a = action( "Node", child, target );
		final var b = action( "Node", new Object(), child );
		final var c = action( "Other", target, null );
		final var items = new ArrayList<>( List.of( a, b, c ) );
		ActionQueueLegacy.InsertActionSorter.INSTANCE.sort( items );
		assertThat( items ).containsExactly( c, a, b );
		assertThat( warning.wasTriggered() ).isFalse();
	}

	private static AbstractEntityInsertAction action(String name, Object instance, Object other) {
		final var action = mock( AbstractEntityInsertAction.class );
		final var persister = mock( EntityPersister.class );
		final var type = mock( EntityType.class );
		when( action.getInstance() ).thenReturn( instance );
		when( action.getEntityName() ).thenReturn( name );
		when( action.getPersister() ).thenReturn( persister );
		when( action.getState() ).thenReturn( new Object[] { other } );
		when( persister.getEntityName() ).thenReturn( name );
		when( persister.getPropertyTypes() ).thenReturn( new Type[] { type } );
		return action;
	}

	@Entity(name = "OrderedCategory")
	@Table(name = "ordered_category")
	static class Category {
		@Id
		Long id;
		@OneToOne(cascade = CascadeType.ALL, orphanRemoval = true)
		Category other;

		Category() {
		}

		Category(Long id) {
			this.id = id;
		}
	}
}
