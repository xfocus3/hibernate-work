package org.hibernate.orm.test.cache;

import java.sql.Blob;
import java.sql.SQLException;

import jakarta.persistence.Basic;
import jakarta.persistence.Cacheable;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;

import org.hibernate.annotations.Cache;
import org.hibernate.annotations.CacheConcurrencyStrategy;
import org.hibernate.cfg.AvailableSettings;
import org.hibernate.testing.bytecode.enhancement.extension.BytecodeEnhanced;
import org.hibernate.testing.orm.junit.DomainModel;
import org.hibernate.testing.orm.junit.Jira;
import org.hibernate.testing.orm.junit.ServiceRegistry;
import org.hibernate.testing.orm.junit.SessionFactory;
import org.hibernate.testing.orm.junit.SessionFactoryScope;
import org.hibernate.testing.orm.junit.Setting;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

@DomainModel(annotatedClasses = {
		EmbeddableBlobCacheTest.Direct.class,
		EmbeddableBlobCacheTest.Nested.class,
		EmbeddableBlobCacheTest.Uncached.class,
		EmbeddableBlobCacheTest.Materialized.class
})
@ServiceRegistry(settings = @Setting(name = AvailableSettings.USE_SECOND_LEVEL_CACHE, value = "true"))
@SessionFactory(generateStatistics = true)
@BytecodeEnhanced(runNotEnhancedAsWell = true)
@Jira("https://hibernate.atlassian.net/browse/HHH-12613")
public class EmbeddableBlobCacheTest {
	private static final byte[] BYTES = { 12, 34, 56 };

	@AfterEach
	void clear(SessionFactoryScope scope) {
		scope.dropData();
		scope.getSessionFactory().getCache().evictAll();
	}

	@Test
	void identifyEmbeddedFailure(SessionFactoryScope scope) {
		final var failure = assertThrows( UnsupportedOperationException.class, () ->
				scope.inTransaction( session -> {
					final var row = new Nested();
					row.id = 2L;
					row.data = new Data();
					row.data.payload = session.getLobHelper().createBlob( BYTES );
					session.persist( row );
					session.flush();
				} ) );
		assertThat( failure ).hasMessage( "Blobs are not cacheable" );
		assertThat( failure.getStackTrace() ).anyMatch( frame -> frame.getMethodName().equals( "disassemble" )
				&& frame.getClassName().contains( "BlobJavaType" ) );
	}

	@Test
	void materializedRoundTrip(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final var row = new Materialized();
			row.id = 4L;
			row.data = new BytesData();
			row.data.payload = BYTES.clone();
			session.persist( row );
		} );
		scope.inTransaction( session -> assertThat( session.find( Materialized.class, 4L ).data.payload )
				.isEqualTo( BYTES ) );
		final var statistics = scope.getSessionFactory().getStatistics();
		statistics.clear();
		scope.inTransaction( session -> assertThat( session.find( Materialized.class, 4L ).data.payload )
				.isEqualTo( BYTES ) );
		assertThat( statistics.getSecondLevelCacheHitCount() ).isEqualTo( 1 );
	}

	@Entity(name = "MaterializedBlob")
	@Cacheable
	@Cache(usage = CacheConcurrencyStrategy.NONSTRICT_READ_WRITE, includeLazy = false)
	public static class Materialized {
		@Id
		Long id;
		@Embedded
		BytesData data;
	}

	@Embeddable
	public static class BytesData {
		@Lob
		@Basic(fetch = FetchType.LAZY)
		byte[] payload;
	}

	@Test
	void uncached(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final var row = new Uncached();
			row.id = 3L;
			row.data = new Data();
			row.data.payload = session.getLobHelper().createBlob( BYTES );
			session.persist( row );
			session.flush();
		} );
		scope.inTransaction( session -> checkBytes( session.find( Uncached.class, 3L ).data.payload ) );
	}

	private static void checkBytes(Blob payload) {
		try {
			assertThat( payload.getBytes( 1, BYTES.length ) ).isEqualTo( BYTES );
		}
		catch (SQLException e) {
			throw new AssertionError( e );
		}
	}

	@Entity(name = "DirectBlob")
	@Cacheable
	@Cache(usage = CacheConcurrencyStrategy.NONSTRICT_READ_WRITE, includeLazy = false)
	public static class Direct {
		@Id
		Long id;
		@Lob
		@Basic(fetch = FetchType.LAZY)
		Blob payload;
	}

	@Entity(name = "NestedBlob")
	@Cacheable
	@Cache(usage = CacheConcurrencyStrategy.NONSTRICT_READ_WRITE, includeLazy = false)
	public static class Nested {
		@Id
		Long id;
		@Embedded
		Data data;
	}

	@Entity(name = "UncachedBlob")
	@Cacheable(false)
	public static class Uncached {
		@Id
		Long id;
		@Embedded
		Data data;
	}

	@Embeddable
	public static class Data {
		@Lob
		@Basic(fetch = FetchType.LAZY)
		Blob payload;
	}
}
