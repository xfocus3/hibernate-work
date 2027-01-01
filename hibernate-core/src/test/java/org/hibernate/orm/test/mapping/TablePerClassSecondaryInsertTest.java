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
	void updateRoot(SessionFactoryScope scope) {
		final Document root = new Document();
		root.id = 1L;
		checkUpdate( scope, root, () -> root.detail = "changed", "base_document", "document_info" );
	}

	@Test
	void updateLeaf(SessionFactoryScope scope) {
		final RecordChild leaf = new RecordChild();
		leaf.id = 2L;
		checkUpdate( scope, leaf, () -> leaf.detail = "changed", "child_record", "child_info" );
	}

	@Test
	void updatePlain(SessionFactoryScope scope) {
		final Plain plain = new Plain();
		plain.id = 3L;
		checkUpdate( scope, plain, () -> plain.detail = "changed", "plain_record", "plain_info" );
	}

	private void checkUpdate(SessionFactoryScope scope, Object entity, Runnable change, String primary, String secondary) {
		scope.inTransaction( session -> {
			session.persist( entity );
			session.flush();
			// Simulate a row supplied by the database rather than by the insert.
			session.createNativeMutationQuery( "insert into " + secondary + " (owner_id, info_text) "
					+ "select id, 'before' from " + primary + " where id not in (select owner_id from " + secondary + ")" )
					.executeUpdate();
			change.run();
			try {
				session.flush();
			}
			catch (SQLGrammarException failure) {
				final String sql = failure.getSQL();
				if ( sql != null && sql.contains( "update " + primary ) ) {
					assertThat( sql ).doesNotContain( "info_text" );
				}
				throw failure;
			}
			assertThat( session.createNativeQuery( "select info_text from " + secondary, String.class )
					.getSingleResult() ).isEqualTo( "changed" );
		} );
	}

	@Entity(name = "Document")
	@Table(name = "base_document")
	@Inheritance(strategy = TABLE_PER_CLASS)
	@SecondaryTable(name = "document_info", pkJoinColumns = @PrimaryKeyJoinColumn(name = "owner_id"))
	public static class Document {
		@Id
		long id;
		@Column(name = "info_text", table = "document_info", insertable = false)
		String detail;
	}

	@Entity(name = "Book")
	@Table(name = "book_document")
	public static class Book extends Document {
	}

	@Entity(name = "Plain")
	@Table(name = "plain_record")
	@SecondaryTable(name = "plain_info", pkJoinColumns = @PrimaryKeyJoinColumn(name = "owner_id"))
	public static class Plain {
		@Id
		long id;
		@Column(name = "info_text", table = "plain_info", insertable = false)
		String detail;
	}

	@Entity(name = "RecordBase")
	@Inheritance(strategy = TABLE_PER_CLASS)
	public static class RecordBase {
		@Id
		long id;
	}

	@Entity(name = "RecordChild")
	@Table(name = "child_record")
	@SecondaryTable(name = "child_info", pkJoinColumns = @PrimaryKeyJoinColumn(name = "owner_id"))
	public static class RecordChild extends RecordBase {
		@Column(name = "info_text", table = "child_info", insertable = false)
		String detail;
	}
}
