package org.hibernate.orm.test.merge;

import java.util.HashMap;
import java.util.Map;

import jakarta.persistence.CascadeType;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.MapKeyJoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Transient;

import org.hibernate.Hibernate;
import org.hibernate.testing.orm.junit.DomainModel;
import org.hibernate.testing.orm.junit.Jira;
import org.hibernate.testing.orm.junit.SessionFactory;
import org.hibernate.testing.orm.junit.SessionFactoryScope;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DomainModel(annotatedClasses = { MergeElementCollectionCallbackTest.Document.class, MergeElementCollectionCallbackTest.Label.class })
@SessionFactory
class MergeElementCollectionCallbackTest {
	@AfterEach
	void cleanUp(SessionFactoryScope scope) {
		scope.dropData();
	}

	@Test
	@Jira("https://hibernate.atlassian.net/browse/HHH-11414")
	void mergeWithEntries(SessionFactoryScope scope) {
		checkCallback( scope, Map.of( "language", "fr" ), true );
	}

	@Test
	void mergeEmptyMap(SessionFactoryScope scope) {
		checkCallback( scope, Map.of(), true );
	}

	@Test
	void persistWithEntries(SessionFactoryScope scope) {
		checkCallback( scope, Map.of( "language", "fr" ), false );
	}

	@Test
	@Jira("https://hibernate.atlassian.net/browse/HHH-11414")
	void keepCallbackChange(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final var source = new Document();
			source.id = 2L;
			source.addDefault = true;
			final var managed = session.merge( source );
			assertThat( source.attributes ).isEmpty();
			assertThat( managed.attributes ).containsEntry( "language", "en" );
			session.flush();
			session.clear();
			assertThat( session.find( Document.class, 2L ).attributes ).containsEntry( "language", "en" );
		} );
	}

	private void checkCallback(SessionFactoryScope scope, Map<String, String> expected, boolean merge) {
		scope.inTransaction( session -> {
			final var source = new Document();
			source.id = 1L;
			source.attributes.putAll( expected );
			final Document managed;
			if ( merge ) {
				managed = session.merge( source );
				assertThat( managed ).isNotSameAs( source );
				assertThat( source.atCallback ).isNull();
			}
			else {
				session.persist( source );
				managed = source;
			}
			assertThat( managed.attributes ).isEqualTo( expected );
			session.flush();
			session.clear();
			assertThat( session.find( Document.class, 1L ).attributes ).isEqualTo( expected );
			assertThat( managed.atCallback ).isNotNull();
			assertThat( managed.atCallback ).isEqualTo( expected );
		} );
	}

	@Test
	void lazyDetachedMapIsNotFetchedOrCleared(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final var source = new Document();
			source.id = 10L;
			source.attributes.put( "language", "fr" );
			session.persist( source );
		} );
		final var detached = scope.fromTransaction( session -> session.find( Document.class, 10L ) );
		assertThat( Hibernate.isInitialized( detached.attributes ) ).isFalse();
		scope.inTransaction( session -> {
			session.merge( detached );
			session.flush();
			session.clear();
			assertThat( Hibernate.isInitialized( detached.attributes ) ).isFalse();
			assertThat( session.find( Document.class, 10L ).attributes ).containsEntry( "language", "fr" );
		} );
	}

	@Test
	void mapWithEntityKey(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final var key = new Label();
			key.id = 20L;
			session.persist( key );
			final var source = new Document();
			source.id = 21L;
			source.keyed.put( key, "kept" );
			final var managed = session.merge( source );
			assertThat( managed.keyCount ).isZero();
			session.flush();
			session.clear();
			assertThat( session.find( Document.class, 21L ).keyed )
					.containsEntry( session.find( Label.class, 20L ), "kept" );
		} );
	}

	@Test
	void mapWithEntityValue(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final var value = new Label();
			value.id = 30L;
			final var source = new Document();
			source.id = 31L;
			source.children.put( "child", value );
			final var managed = session.merge( source );
			assertThat( managed.childCount ).isZero();
			assertThat( managed.children.get( "child" ) ).isNotSameAs( value );
			session.flush();
			session.clear();
			assertThat( session.find( Document.class, 31L ).children.get( "child" ).id ).isEqualTo( 30L );
		} );
	}

	@Entity(name = "CallbackLabel")
	public static class Label {
		@Id
		Long id;
	}

	@Entity(name = "CallbackDocument")
	@EntityListeners(Listener.class)
	public static class Document {
		@Id
		Long id;
		boolean addDefault;
		@ElementCollection
		@MapKeyJoinColumn(name = "label_id")
		Map<Label, String> keyed = new HashMap<>();
		@OneToMany(cascade = CascadeType.ALL)
		Map<String, Label> children = new HashMap<>();
		@Transient
		int keyCount = -1;
		@Transient
		int childCount = -1;
		@ElementCollection
		Map<String, String> attributes = new HashMap<>();
		@Transient
		Map<String, String> atCallback;
	}

	public static class Listener {
		@PrePersist
		public void beforeInsert(Document document) {
			document.atCallback = new HashMap<>( document.attributes );
			document.keyCount = document.keyed.size();
			document.childCount = document.children.size();
			if ( document.addDefault ) {
				document.attributes.putIfAbsent( "language", "en" );
			}
		}
	}
}
