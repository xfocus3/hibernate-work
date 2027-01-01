package org.hibernate.orm.test.nationalized;

import jakarta.persistence.Column;
import jakarta.persistence.DiscriminatorColumn;
import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Inheritance;
import jakarta.persistence.InheritanceType;
import jakarta.persistence.Table;

import org.hibernate.cfg.AvailableSettings;
import org.hibernate.dialect.OracleDialect;
import org.hibernate.testing.orm.junit.DomainModel;
import org.hibernate.testing.orm.junit.ServiceRegistry;
import org.hibernate.testing.orm.junit.SessionFactory;
import org.hibernate.testing.orm.junit.SessionFactoryScope;
import org.hibernate.testing.orm.junit.Setting;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@ServiceRegistry(settings = @Setting(name = AvailableSettings.USE_NATIONALIZED_CHARACTER_DATA, value = "true"))
@DomainModel(annotatedClasses = {JoinedDiscriminatorJdbcTest.Document.class, JoinedDiscriminatorJdbcTest.Invoice.class})
@SessionFactory
class JoinedDiscriminatorJdbcTest {
	@Test
	void discriminatorStorage(SessionFactoryScope scope) {
		scope.inTransaction( session -> session.doWork( connection -> {
			try ( var statement = connection.createStatement();
					var result = statement.executeQuery( "select doc_kind, doc_title from nat_document where 1=0" ) ) {
				final var metadata = result.getMetaData();
				final boolean oracle = scope.getSessionFactory().getJdbcServices().getDialect() instanceof OracleDialect;
				final var expected = oracle ? "nvarchar2" : "nvarchar";
				assertThat( metadata.getColumnTypeName( 2 ) ).isEqualToIgnoringCase( expected );
				assertThat( metadata.getColumnTypeName( 1 ) ).isEqualToIgnoringCase( expected );
			}
		} ) );
	}

	@Test
	void readOnlyProjection(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final var invoice = new Invoice();
			invoice.id = 1L;
			invoice.title = "فاتورة";
			session.persist( invoice );
		} );
		scope.inTransaction( session -> {
			final var document = session.find( Document.class, 1L );
			assertThat( document ).isInstanceOf( Invoice.class );
			assertThat( document.kind ).isEqualTo( "invoice" );
			assertThat( document.title ).isEqualTo( "فاتورة" );
		} );
	}

	@Entity(name = "NationalizedDocument")
	@Table(name = "nat_document")
	@Inheritance(strategy = InheritanceType.JOINED)
	@DiscriminatorColumn(name = "doc_kind", length = 10)
	static abstract class Document {
		@Id
		long id;
		@Column(name = "doc_title")
		String title;
		@Column(name = "doc_kind", insertable = false, updatable = false, length = 10)
		String kind;
	}

	@Entity(name = "NationalizedInvoice")
	@Table(name = "nat_invoice")
	@DiscriminatorValue("invoice")
	static class Invoice extends Document {
	}
}
