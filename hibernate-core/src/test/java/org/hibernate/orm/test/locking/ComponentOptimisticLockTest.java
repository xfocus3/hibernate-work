package org.hibernate.orm.test.locking;

import java.util.Locale;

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
import org.hibernate.cfg.FlushSettings;
import org.hibernate.metamodel.mapping.EmbeddableValuedModelPart;
import org.hibernate.testing.orm.junit.DomainModel;
import org.hibernate.testing.orm.junit.ServiceRegistry;
import org.hibernate.testing.orm.junit.Setting;
import org.hibernate.testing.orm.junit.Jira;
import org.hibernate.testing.orm.junit.SessionFactory;
import org.hibernate.testing.orm.junit.SessionFactoryScope;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

@DomainModel(annotatedClasses = ComponentOptimisticLockTest.Holder.class)
@SessionFactory(useCollectingStatementInspector = true)
@ServiceRegistry(settings = @Setting(name = FlushSettings.FLUSH_QUEUE_TYPE, value = "legacy"))
@Jira("https://hibernate.atlassian.net/browse/HHH-9586")
class ComponentOptimisticLockTest {
	@Test
	void verifyLeafMetadata(SessionFactoryScope scope) {
		final var holder = scope.getSessionFactory().getMappingMetamodel().getEntityDescriptor( Holder.class );
		final var details = (EmbeddableValuedModelPart) holder.findAttributeMapping( "details" );
		final var component = details.getEmbeddableTypeDescriptor();
		final var note = component.findAttributeMapping( "note" );
		final var title = component.findAttributeMapping( "title" );
		assertThat( note.getAttributeMetadata().isIncludedInOptimisticLocking() ).isFalse();
		assertThat( title.getAttributeMetadata().isIncludedInOptimisticLocking() ).isTrue();
		assertThat( note.getDeclaringType() ).isSameAs( component );
	}

	@BeforeEach
	void setUp(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final var holder = new Holder();
			holder.id = 1L;
			holder.details = new Details();
			holder.details.note = "initial";
			holder.details.title = "initial";
			session.persist( holder );
		} );
	}

	@AfterEach
	void tearDown(SessionFactoryScope scope) {
		scope.dropData();
	}

	@Test
	void excludedAttribute(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final var holder = session.find( Holder.class, 1L );
			session.createNativeMutationQuery( "update lock_holder set note_text = 'other' where id = 1" )
					.executeUpdate();
			holder.details.note = "changed";
			session.flush();
			session.clear();
			assertThat( session.find( Holder.class, 1L ).details.note ).isEqualTo( "changed" );
		} );
	}

	@Test
	void includedAttribute(SessionFactoryScope scope) {
		assertThrows( OptimisticLockException.class, () -> scope.inTransaction( session -> {
			final var holder = session.find( Holder.class, 1L );
			session.createNativeMutationQuery( "update lock_holder set title_text = 'other' where id = 1" )
					.executeUpdate();
			holder.details.title = "changed";
			session.flush();
		} ) );
	}

	@Test
	void updateWithoutConflict(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final var holder = session.find( Holder.class, 1L );
			holder.details.note = "changed";
			session.flush();
			session.clear();
			assertThat( session.find( Holder.class, 1L ).details.note ).isEqualTo( "changed" );
		} );
	}

	@Test
	void onlyExcludeFromRestriction(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final var holder = session.find( Holder.class, 1L );
			final var inspector = scope.getCollectingStatementInspector();
			inspector.clear();
			holder.details.note = "changed";
			holder.details.title = "changed";
			session.flush();
			assertThat( inspector.getSqlQueries() ).hasSize( 1 );
			final String sql = inspector.getSqlQueries().get( 0 ).toLowerCase( Locale.ROOT );
			final int where = sql.indexOf( " where " );
			assertThat( where ).isPositive();
			assertThat( sql.substring( 0, where ) ).contains( "note_text", "title_text" );
			assertThat( sql.substring( where ) ).contains( "title_text" ).doesNotContain( "note_text" );
		} );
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
