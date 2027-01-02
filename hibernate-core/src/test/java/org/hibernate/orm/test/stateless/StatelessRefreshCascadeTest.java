package org.hibernate.orm.test.stateless;

import java.util.List;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import org.hibernate.testing.orm.junit.DomainModel;
import org.hibernate.testing.orm.junit.JiraKey;
import org.hibernate.testing.orm.junit.SessionFactory;
import org.hibernate.testing.orm.junit.SessionFactoryScope;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static jakarta.persistence.CascadeType.REFRESH;
import static jakarta.persistence.FetchType.LAZY;
import static org.hibernate.Hibernate.isInitialized;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

@JiraKey("HHH-20024")
@DomainModel(annotatedClasses = { StatelessRefreshCascadeTest.Book.class, StatelessRefreshCascadeTest.Author.class })
@SessionFactory
class StatelessRefreshCascadeTest {
	@BeforeEach
	void setUp(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			var book = new Book();
			book.id = 1;
			book.title = "Stored";
			book.writer = new Author();
			book.writer.id = 2;
			book.editor = new Author();
			book.editor.id = 3;
			session.persist( book.writer );
			session.persist( book.editor );
			session.persist( book );
		} );
	}

	@AfterEach
	void tearDown(SessionFactoryScope scope) {
		scope.getSessionFactory().getSchemaManager().truncate();
	}

	@Test
	void ordinaryLoad(SessionFactoryScope scope) {
		scope.inStatelessTransaction( session -> checkBook( session.get( Book.class, 1 ) ) );
	}

	@Test
	void refresh(SessionFactoryScope scope) {
		var book = detachedBook( scope );
		scope.inStatelessTransaction( session -> session.refresh( book ) );
		checkBook( book );
	}

	@Test
	void refreshMultiple(SessionFactoryScope scope) {
		var book = detachedBook( scope );
		scope.inStatelessTransaction( session -> session.refreshMultiple( List.of( book ) ) );
		checkBook( book );
	}

	private static Book detachedBook(SessionFactoryScope scope) {
		var book = scope.fromSession( session -> session.find( Book.class, 1 ) );
		book.title = "Changed";
		return book;
	}

	private static void checkBook(Book book) {
		assertEquals( "Stored", book.title );
		assertNotNull( book.editor );
		assertFalse( isInitialized( book.editor ) );
		assertNotNull( book.writer );
		assertFalse( isInitialized( book.writer ) );
	}

	@Entity(name = "Book")
	@Table(name = "refresh_book")
	static class Book {
		@Id int id;
		String title;
		@ManyToOne(fetch = LAZY, cascade = REFRESH) Author writer;
		@ManyToOne(fetch = LAZY) Author editor;
	}

	@Entity(name = "Author")
	@Table(name = "refresh_author")
	static class Author {
		@Id int id;
	}
}
