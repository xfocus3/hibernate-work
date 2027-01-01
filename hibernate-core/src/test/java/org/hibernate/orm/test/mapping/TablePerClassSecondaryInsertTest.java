package org.hibernate.orm.test.mapping;

import org.hibernate.exception.SQLGrammarException;

import org.hibernate.testing.orm.junit.DomainModel;
import org.hibernate.testing.orm.junit.JiraKey;
import org.hibernate.testing.orm.junit.SessionFactory;
import org.hibernate.testing.orm.junit.SessionFactoryScope;
import org.junit.jupiter.api.Test;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Inheritance;
import jakarta.persistence.PrimaryKeyJoinColumn;
import jakarta.persistence.SecondaryTable;
import jakarta.persistence.Table;

import static jakarta.persistence.InheritanceType.TABLE_PER_CLASS;
import static org.assertj.core.api.Assertions.assertThat;

@JiraKey("HHH-12676")
@DomainModel(annotatedClasses = {
		TablePerClassSecondaryInsertTest.Document.class,
		TablePerClassSecondaryInsertTest.Book.class,
		TablePerClassSecondaryInsertTest.Plain.class,
		TablePerClassSecondaryInsertTest.RecordBase.class,
		TablePerClassSecondaryInsertTest.RecordChild.class
})
@SessionFactory
public class TablePerClassSecondaryInsertTest {
	@Test
	void rootInsert(SessionFactoryScope scope) {
		insertDocument( scope, new Document(), 1L, "base_document" );
	}

	@Test
	void subtypeInsert(SessionFactoryScope scope) {
		insertDocument( scope, new Book(), 2L, "book_document" );
	}

	private void insertDocument(SessionFactoryScope scope, Document document, long id, String primaryTable) {
		document.id = id;
		document.detail = "detail";
		scope.inTransaction( session -> {
			session.persist( document );
			try {
				session.flush();
			}
			catch (SQLGrammarException failure) {
				final String sql = failure.getSQL();
				if ( sql != null && sql.contains( "insert into " + primaryTable ) ) {
					assertThat( sql ).doesNotContain( "info_text" );
				}
				throw failure;
			}
			assertThat( session.createNativeQuery(
					"select info_text from document_info where document_id = :id", String.class )
					.setParameter( "id", id ).getSingleResult() ).isEqualTo( "detail" );
		} );
	}

	@Test
	void secondaryWithoutInheritance(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final Plain plain = new Plain();
			plain.id = 3L;
			plain.detail = "plain";
			session.persist( plain );
			session.flush();
			session.clear();
			assertThat( session.find( Plain.class, 3L ).detail ).isEqualTo( "plain" );
		} );
	}

	@Test
	void inheritanceWithoutSecondary(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final RecordChild child = new RecordChild();
			child.id = 4L;
			child.detail = "record";
			session.persist( child );
			session.flush();
			session.clear();
			assertThat( session.find( RecordChild.class, 4L ).detail ).isEqualTo( "record" );
		} );
	}

	@Entity(name = "Document")
	@Table(name = "base_document")
	@Inheritance(strategy = TABLE_PER_CLASS)
	@SecondaryTable(name = "document_info", pkJoinColumns = @PrimaryKeyJoinColumn(name = "document_id"))
	public static class Document {
		@Id
		long id;
		@Column(name = "info_text", table = "document_info")
		String detail;
	}

	@Entity(name = "Book")
	@Table(name = "book_document")
	public static class Book extends Document {
	}

	@Entity(name = "Plain")
	@SecondaryTable(name = "plain_info", pkJoinColumns = @PrimaryKeyJoinColumn(name = "plain_id"))
	public static class Plain {
		@Id
		long id;
		@Column(name = "info_text", table = "plain_info")
		String detail;
	}

	@Entity(name = "RecordBase")
	@Inheritance(strategy = TABLE_PER_CLASS)
	public static class RecordBase {
		@Id
		long id;
		String detail;
	}

	@Entity(name = "RecordChild")
	public static class RecordChild extends RecordBase {
	}
}
