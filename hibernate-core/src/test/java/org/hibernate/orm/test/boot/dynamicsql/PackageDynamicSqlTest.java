package org.hibernate.orm.test.boot.dynamicsql;

import java.util.Locale;

import org.hibernate.testing.orm.domain.gambit.BasicEntity;
import org.hibernate.testing.orm.junit.DomainModel;
import org.hibernate.testing.orm.junit.DomainModelScope;
import org.hibernate.testing.orm.junit.JiraKey;
import org.hibernate.testing.orm.junit.SessionFactory;
import org.hibernate.testing.orm.junit.SessionFactoryScope;
import org.junit.jupiter.api.Test;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@JiraKey("HHH-2562")
@DomainModel(annotatedClasses = { PackageDynamicSqlTest.Book.class, BasicEntity.class })
@SessionFactory(useCollectingStatementObserver = true)
class PackageDynamicSqlTest {
	@Test
	void packageScope(DomainModelScope scope) {
		final var outside = scope.getEntityBinding( BasicEntity.class );
		assertFalse( outside.useDynamicInsert() );
		assertFalse( outside.useDynamicUpdate() );
		final var book = scope.getEntityBinding( Book.class );
		assertTrue( book.useDynamicInsert() );
		assertTrue( book.useDynamicUpdate() );
	}

	@Test
	void generatedSql(SessionFactoryScope scope) {
		final var observer = scope.getCollectingStatementObserver();
		observer.clear();
		scope.inTransaction( session -> {
			final var book = new Book();
			book.id = 1;
			book.title = "First";
			session.persist( book );
			session.flush();
			book.title = "Second";
		} );
		final var statements = observer.getSqlQueries();
		assertEquals( 2, statements.size() );
		for ( String statement : statements ) {
			final String sql = statement.toLowerCase( Locale.ROOT );
			assertTrue( sql.contains( "title" ), sql );
			assertFalse( sql.contains( "summary" ), sql );
		}
		scope.inTransaction( session -> assertEquals( "Second", session.find( Book.class, 1 ).title ) );
	}

	@Entity(name = "Book")
	static class Book {
		@Id
		int id;
		String title;
		String summary;
	}
}
