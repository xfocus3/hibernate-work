package org.hibernate.orm.test.jpa.callbacks;

import org.hibernate.testing.orm.junit.DomainModel;
import org.hibernate.testing.orm.junit.JiraKey;
import org.hibernate.testing.orm.junit.SessionFactory;
import org.hibernate.testing.orm.junit.SessionFactoryScope;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.PreInsert;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Version;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@JiraKey("HHH-21567")
@DomainModel(annotatedClasses = { PreInsertVersionTest.Book.class, PreInsertVersionTest.PlainBook.class })
@SessionFactory
public class PreInsertVersionTest {
	@AfterEach
	void cleanup(SessionFactoryScope scope) {
		scope.getSessionFactory().getSchemaManager().truncate();
	}

	@Test
	void withPreInsert(SessionFactoryScope scope) {
		checkUpdate( scope, new Book() );
	}

	@Test
	void withoutPreInsert(SessionFactoryScope scope) {
		checkUpdate( scope, new PlainBook() );
	}

	private void checkUpdate(SessionFactoryScope scope, Publication book) {
		scope.inTransaction( session -> {
			session.persist( book );
			book.title = "revised";
		} );
		scope.inTransaction( session -> {
			final var stored = session.find( book.getClass(), book.id );
			assertEquals( "revised", stored.title );
			assertTrue( stored.changed );
			assertEquals( 1, stored.version );
			stored.title = "second edition";
		} );
		scope.inTransaction( session -> {
			final var stored = session.find( book.getClass(), book.id );
			assertEquals( "second edition", stored.title );
			assertEquals( 2, stored.version );
		} );
	}

	@Test
	void insertOnly(SessionFactoryScope scope) {
		scope.inTransaction( session -> session.persist( new Book() ) );
		scope.inTransaction( session -> {
			final var stored = session.find( Book.class, 1L );
			assertEquals( "inserted", stored.title );
			assertEquals( 0, stored.version );
		} );
	}

	@MappedSuperclass
	static class Publication {
		@Id
		Long id = 1L;
		@Version
		int version;
		String title = "original";
		boolean changed;

		@PreUpdate
		void markChanged() {
			changed = true;
		}
	}

	@Entity(name = "Book")
	@EntityListeners(InsertListener.class)
	static class Book extends Publication {
	}

	@Entity(name = "PlainBook")
	static class PlainBook extends Publication {
	}

	public static class InsertListener {
		@PreInsert
		public void beforeInsert(Book book) {
			if ( "original".equals( book.title ) ) {
				book.title = "inserted";
			}
		}
	}
}
