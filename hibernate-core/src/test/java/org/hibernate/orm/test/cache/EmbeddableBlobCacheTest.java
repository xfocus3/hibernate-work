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

@DomainModel(annotatedClasses = {
		EmbeddableBlobCacheTest.Direct.class,
		EmbeddableBlobCacheTest.Nested.class,
		EmbeddableBlobCacheTest.Uncached.class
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
	void direct(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final var row = new Direct();
			row.id = 1L;
			row.payload = session.getLobHelper().createBlob( BYTES );
			session.persist( row );
			session.flush();
		} );
		scope.inTransaction( session -> checkBytes( session.find( Direct.class, 1L ).payload ) );
	}

	@Test
	void embedded(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final var row = new Nested();
			row.id = 2L;
			row.data = new Data();
			row.data.payload = session.getLobHelper().createBlob( BYTES );
			session.persist( row );
			session.flush();
		} );
		scope.inTransaction( session -> checkBytes( session.find( Nested.class, 2L ).data.payload ) );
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
