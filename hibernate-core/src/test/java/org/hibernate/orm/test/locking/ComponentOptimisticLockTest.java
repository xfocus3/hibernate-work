package org.hibernate.orm.test.locking;

import org.hibernate.cfg.FlushSettings;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.OptimisticLockException;
import jakarta.persistence.Table;

import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.OptimisticLock;
import org.hibernate.annotations.OptimisticLockType;
import org.hibernate.annotations.OptimisticLocking;
import org.hibernate.testing.orm.junit.DomainModel;
import org.hibernate.testing.orm.junit.Jira;
import org.hibernate.testing.orm.junit.ServiceRegistry;
import org.hibernate.testing.orm.junit.SessionFactory;
import org.hibernate.testing.orm.junit.Setting;
import org.hibernate.testing.orm.junit.SessionFactoryScope;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

@DomainModel(annotatedClasses = { ComponentOptimisticLockTest.Holder.class, ComponentOptimisticLockTest.AllHolder.class })
@SessionFactory
@Jira("https://hibernate.atlassian.net/browse/HHH-9586")
abstract class ComponentOptimisticLockTest {
	@BeforeEach
	void prepare(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final var dirty = new Holder();
			dirty.id = 1L;
			dirty.details = new Details();
			dirty.details.title = "protected";
			session.persist( dirty );
			final var all = new AllHolder();
			all.id = 2L;
			all.details = new Details();
			all.details.note = "excluded";
			session.persist( all );
		} );
	}

	@AfterEach
	void tearDown(SessionFactoryScope scope) {
		scope.dropData();
	}

	@Test
	void dirtyNullExcluded(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final var row = session.find( Holder.class, 1L );
			session.createNativeMutationQuery( "update lock_holder set note_text = 'other' where id = 1" ).executeUpdate();
			row.details.note = "changed";
			session.flush();
			session.clear();
			assertThat( session.find( Holder.class, 1L ).details.note ).isEqualTo( "changed" );
		} );
	}

	@Test
	void dirtyStillChecksSibling(SessionFactoryScope scope) {
		assertThrows( OptimisticLockException.class, () -> scope.inTransaction( session -> {
			final var row = session.find( Holder.class, 1L );
			session.createNativeMutationQuery( "update lock_holder set title_text = 'other' where id = 1" ).executeUpdate();
			row.details.title = "changed";
			session.flush();
		} ) );
	}

	@Test
	void allSkipsExcluded(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final var row = session.find( AllHolder.class, 2L );
			session.createNativeMutationQuery( "update all_holder set note_text = 'other' where id = 2" ).executeUpdate();
			row.details.note = "changed";
			session.flush();
			session.clear();
			assertThat( session.find( AllHolder.class, 2L ).details.note ).isEqualTo( "changed" );
		} );
	}

	@Test
	void allStillChecksNullSibling(SessionFactoryScope scope) {
		assertThrows( OptimisticLockException.class, () -> scope.inTransaction( session -> {
			final var row = session.find( AllHolder.class, 2L );
			session.createNativeMutationQuery( "update all_holder set title_text = 'other' where id = 2" ).executeUpdate();
			row.details.title = "changed";
			session.flush();
		} ) );
	}

	@Entity(name = "AllHolder")
	@Table(name = "all_holder")
	@DynamicUpdate
	@OptimisticLocking(type = OptimisticLockType.ALL)
	static class AllHolder {
		@Id
		Long id;
		@Embedded
		Details details;
	}

	@Entity(name = "LockHolder")
	@Table(name = "lock_holder")
	@DynamicUpdate
	@OptimisticLocking(type = OptimisticLockType.DIRTY)
	static class Holder {
		@Id
		Long id;
		@Embedded
		Details details;
	}

	@Embeddable
	static class Details {
		@Column(name = "note_text")
		@OptimisticLock(excluded = true)
		String note;
		@Column(name = "title_text")
		String title;
	}
}

@ServiceRegistry(settings = @Setting(name = FlushSettings.FLUSH_QUEUE_TYPE, value = "legacy"))
class ComponentLegacyBoundaryTest extends ComponentOptimisticLockTest {
}

@ServiceRegistry(settings = @Setting(name = FlushSettings.FLUSH_QUEUE_TYPE, value = "graph"))
class ComponentGraphBoundaryTest extends ComponentOptimisticLockTest {
}
