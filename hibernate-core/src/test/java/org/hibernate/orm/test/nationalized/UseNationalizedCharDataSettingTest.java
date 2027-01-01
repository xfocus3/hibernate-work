package org.hibernate.orm.test.nationalized;

import jakarta.persistence.DiscriminatorColumn;
import jakarta.persistence.DiscriminatorType;
import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;
import jakarta.persistence.Inheritance;
import jakarta.persistence.InheritanceType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.boot.Metadata;
import org.hibernate.boot.MetadataSources;
import org.hibernate.boot.registry.StandardServiceRegistry;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;
import org.hibernate.cfg.AvailableSettings;
import org.hibernate.dialect.Dialect;
import org.hibernate.dialect.OracleDialect;
import org.hibernate.dialect.PostgreSQLDialect;
import org.hibernate.dialect.SQLServerDialect;
import org.hibernate.dialect.type.spi.NationalizationSupport;
import org.hibernate.mapping.PersistentClass;
import org.hibernate.mapping.Property;
import org.hibernate.testing.orm.junit.BaseUnitTest;
import org.hibernate.testing.orm.junit.JiraKey;
import org.hibernate.testing.util.ServiceRegistryUtil;
import org.hibernate.type.BasicType;
import org.hibernate.type.descriptor.java.CharacterJavaType;
import org.hibernate.type.descriptor.java.StringJavaType;
import org.hibernate.type.descriptor.jdbc.spi.JdbcTypeRegistry;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.sql.Types;

import static org.assertj.core.api.Assertions.assertThat;


/**
 * Test the use of {@value AvailableSettings#USE_NATIONALIZED_CHARACTER_DATA}
 * to indicate that nationalized character data should be used.
 *
 * @author Steve Ebersole
 */
@BaseUnitTest
public class UseNationalizedCharDataSettingTest {

	@Test
	@JiraKey(value = "HHH-10528")
	public void testSetting() {
		final StandardServiceRegistry ssr = ServiceRegistryUtil.serviceRegistryBuilder()
				.applySetting( AvailableSettings.USE_NATIONALIZED_CHARACTER_DATA, true )
				.build();

		try {
			final MetadataSources ms = new MetadataSources( ssr );
			ms.addAnnotatedClass( NationalizedBySettingEntity.class );

			final Metadata metadata = ms.buildMetadata();
			final JdbcTypeRegistry jdbcTypeRegistry = metadata.getDatabase()
					.getTypeConfiguration()
					.getJdbcTypeRegistry();
			final PersistentClass pc = metadata.getEntityBinding( NationalizedBySettingEntity.class.getName() );
			final Property nameAttribute = pc.getProperty( "name" );
			final BasicType<?> type = (BasicType<?>) nameAttribute.getType();
			final Dialect dialect = metadata.getDatabase().getDialect();
			assertThat( type.getJavaTypeDescriptor() ).isSameAs( StringJavaType.INSTANCE );
			if ( dialect.getNationalizationSupport() != NationalizationSupport.EXPLICIT ) {
				Assertions.assertSame( jdbcTypeRegistry.getDescriptor( Types.VARCHAR ), type.getJdbcType() );
			}
			else {
				Assertions.assertSame( jdbcTypeRegistry.getDescriptor( Types.NVARCHAR ), type.getJdbcType() );
			}

		}
		finally {
			StandardServiceRegistryBuilder.destroy( ssr );
		}
	}

	@Test
	@JiraKey(value = "HHH-11205")
	public void testSettingOnCharType() {
		final StandardServiceRegistry ssr = ServiceRegistryUtil.serviceRegistryBuilder()
				.applySetting( AvailableSettings.USE_NATIONALIZED_CHARACTER_DATA, true )
				.build();

		try {
			final MetadataSources ms = new MetadataSources( ssr );
			ms.addAnnotatedClass( NationalizedBySettingEntity.class );

			final Metadata metadata = ms.buildMetadata();
			final JdbcTypeRegistry jdbcTypeRegistry = metadata.getDatabase()
					.getTypeConfiguration()
					.getJdbcTypeRegistry();
			final PersistentClass pc = metadata.getEntityBinding( NationalizedBySettingEntity.class.getName() );
			final Property nameAttribute = pc.getProperty( "flag" );
			final BasicType<?> type = (BasicType<?>) nameAttribute.getType();
			final Dialect dialect = metadata.getDatabase().getDialect();
			assertThat( type.getJavaTypeDescriptor() ).isSameAs( CharacterJavaType.INSTANCE );
			if ( dialect.getNationalizationSupport() != NationalizationSupport.EXPLICIT ) {
				Assertions.assertSame( jdbcTypeRegistry.getDescriptor( Types.CHAR ), type.getJdbcType() );
			}
			else {
				Assertions.assertSame( jdbcTypeRegistry.getDescriptor( Types.NCHAR ), type.getJdbcType() );
			}

		}
		finally {
			StandardServiceRegistryBuilder.destroy( ssr );
		}
	}

	@Entity(name = "NationalizedBySettingEntity")
	@Table(name = "nationalized_by_setting_entity")
	public static class NationalizedBySettingEntity {
		@Id
		@GeneratedValue
		private long id;

		String name;
		char flag;
	}

	@Test
	@JiraKey("HHH-10731")
	void sqlServerDiscriminator() {
		checkDiscriminator( SQLServerDialect.class, true, Types.NVARCHAR );
	}

	@Test
	void oracleDiscriminator() {
		checkDiscriminator( OracleDialect.class, true, Types.NVARCHAR );
	}

	@Test
	void disabledNationalization() {
		checkDiscriminator( SQLServerDialect.class, false, Types.VARCHAR );
	}

	@Test
	void implicitNationalization() {
		checkDiscriminator( PostgreSQLDialect.class, true, Types.VARCHAR );
	}

	private void checkDiscriminator(Class<? extends Dialect> dialect, boolean enabled, int expectedType) {
		try ( var registry = new StandardServiceRegistryBuilder()
				.applySetting( AvailableSettings.DIALECT, dialect )
				.applySetting( AvailableSettings.ALLOW_METADATA_ON_BOOT, false )
				.applySetting( AvailableSettings.USE_NATIONALIZED_CHARACTER_DATA, enabled )
				.build() ) {
			final var metadata = new MetadataSources( registry )
					.addAnnotatedClass( Document.class )
					.addAnnotatedClass( Invoice.class )
					.addAnnotatedClass( Product.class )
					.addAnnotatedClass( Book.class )
					.buildMetadata();
			final var document = metadata.getEntityBinding( Document.class.getName() );
			final var product = metadata.getEntityBinding( Product.class.getName() );
			final var ordinary = (BasicType<?>) document.getProperty( "title" ).getType();
			final var number = (BasicType<?>) product.getDiscriminator().getType();
			final var text = (BasicType<?>) document.getDiscriminator().getType();
			assertThat( ordinary.getJdbcType().getJdbcTypeCode() ).isEqualTo( expectedType );
			assertThat( number.getJdbcType().getJdbcTypeCode() ).isEqualTo( Types.INTEGER );
			assertThat( text.getJdbcType().getJdbcTypeCode() ).isEqualTo( expectedType );
			final var column = document.getDiscriminator().getColumns().get( 0 );
			assertThat( column.getLength() ).isEqualTo( 10L );
			if ( dialect == SQLServerDialect.class ) {
				assertThat( column.getSqlType( metadata ) ).isEqualToIgnoringCase( enabled ? "nvarchar(10)" : "varchar(10)" );
			}
			else if ( dialect == OracleDialect.class ) {
				assertThat( column.getSqlType( metadata ) ).isEqualToIgnoringCase( "nvarchar2(10)" );
			}
		}
	}

	@Entity(name = "Document")
	@Inheritance(strategy = InheritanceType.JOINED)
	@DiscriminatorColumn(name = "doc_kind", length = 10)
	static abstract class Document {
		@Id
		long id;
		String title;
	}

	@Entity(name = "Invoice")
	@DiscriminatorValue("invoice")
	static class Invoice extends Document {
	}

	@Entity(name = "Product")
	@Inheritance(strategy = InheritanceType.JOINED)
	@DiscriminatorColumn(name = "product_kind", discriminatorType = DiscriminatorType.INTEGER)
	static abstract class Product {
		@Id
		long id;
	}

	@Entity(name = "Book")
	@DiscriminatorValue("1")
	static class Book extends Product {
	}
}
