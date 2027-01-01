package org.hibernate.orm.test.merge;

import java.util.HashMap;
import java.util.Map;

import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Transient;

import org.hibernate.testing.orm.junit.DomainModel;
import org.hibernate.testing.orm.junit.Jira;
import org.hibernate.testing.orm.junit.SessionFactory;
import org.hibernate.testing.orm.junit.SessionFactoryScope;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DomainModel(annotatedClasses = MergeElementCollectionCallbackTest.Document.class)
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

	@Entity(name = "CallbackDocument")
	@EntityListeners(Listener.class)
	public static class Document {
		@Id
		Long id;
		boolean addDefault;
		@ElementCollection
		Map<String, String> attributes = new HashMap<>();
		@Transient
		Map<String, String> atCallback;
	}

	public static class Listener {
		@PrePersist
		public void beforeInsert(Document document) {
			document.atCallback = new HashMap<>( document.attributes );
			if ( document.addDefault ) {
				document.attributes.putIfAbsent( "language", "en" );
			}
		}
	}
}
