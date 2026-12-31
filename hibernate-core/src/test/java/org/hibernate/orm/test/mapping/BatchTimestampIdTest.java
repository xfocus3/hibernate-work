package org.hibernate.orm.test.mapping;

import java.time.OffsetDateTime;

import org.hibernate.annotations.BatchSize;
import org.hibernate.testing.orm.junit.DomainModel;
import org.hibernate.testing.orm.junit.Jira;
import org.hibernate.testing.orm.junit.SessionFactory;
import org.hibernate.testing.orm.junit.SessionFactoryScope;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

// Diagnostic based on Christian Thiel's report and Andrea Boriero's PR #6856.
@Jira("https://hibernate.atlassian.net/browse/HHH-16791")
@DomainModel(annotatedClasses = BatchTimestampIdTest.Booking.class)
@SessionFactory
class BatchTimestampIdTest {
	private static final OffsetDateTime EXACT = OffsetDateTime.parse( "2024-01-01T10:00:00.123456Z" );
	private static final OffsetDateTime EXTRA = EXACT.plusNanos( 123 );

	@BeforeEach
	void prepare(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			session.createMutationQuery( "delete from Booking" ).executeUpdate();
			session.persist( new Booking( 1L, EXACT ) );
			session.persist( new Booking( 2L, EXTRA ) );
			session.persist( new Booking( 3L, EXACT ) );
		} );
	}

	@Test
	void exactWithoutQueuedReference(SessionFactoryScope scope) {
		find( scope, 1L, EXACT, false );
	}

	@Test
	void queryWithExactDigits(SessionFactoryScope scope) {
		scope.inTransaction( session -> assertEquals( 1, session.createQuery(
				"from Booking b where b.number = :n and b.booked = :t", Booking.class )
				.setParameter( "n", 1L ).setParameter( "t", EXACT ).getResultList().size() ) );
	}

	@Test
	void exactWithQueuedReference(SessionFactoryScope scope) {
		find( scope, 1L, EXACT, true );
	}

	@Test
	void extraDigitsWithQueuedReference(SessionFactoryScope scope) {
		find( scope, 2L, EXTRA, true );
	}

	@Test
	void extraDigitsWithoutQueuedReference(SessionFactoryScope scope) {
		find( scope, 2L, EXTRA, false );
	}

	@Test
	void storedPrecisionWithQueuedReference(SessionFactoryScope scope) {
		find( scope, 2L, EXACT, true );
	}

	@Test
	void queryWithExtraDigits(SessionFactoryScope scope) {
		scope.inTransaction( session -> assertEquals( 1, session.createQuery(
				"from Booking b where b.number = :n and b.booked = :t", Booking.class )
				.setParameter( "n", 2L ).setParameter( "t", EXTRA ).getResultList().size() ) );
	}

	@Test
	void verifyStoredValue(SessionFactoryScope scope) {
		scope.inTransaction( session -> assertEquals( EXACT, session.createQuery(
				"select b.booked from Booking b where b.number = 2", OffsetDateTime.class ).getSingleResult() ) );
	}

	private void find(SessionFactoryScope scope, Long number, OffsetDateTime booked, boolean enqueue) {
		scope.inTransaction( session -> {
			assertEquals( 3L, session.createQuery( "select count(*) from Booking", Long.class ).getSingleResult() );
			if ( enqueue ) {
				session.getReference( Booking.class, new Key( 3L, EXACT ) );
			}
			assertNotNull( session.find( Booking.class, new Key( number, booked ) ) );
		} );
	}

	public static class Key implements java.io.Serializable {
		public OffsetDateTime booked;
		public Long number;

		public Key() {}

		Key(Long number, OffsetDateTime booked) {
			this.number = number;
			this.booked = booked;
		}

		@Override
		public boolean equals(Object other) {
			return other instanceof Key key && number.equals( key.number ) && booked.equals( key.booked );
		}

		@Override
		public int hashCode() {
			return java.util.Objects.hash( number, booked );
		}
	}

	@Entity(name = "Booking")
	@IdClass(Key.class)
	@BatchSize(size = 2)
	public static class Booking {
		@Id
		@Column(name = "booking_no")
		Long number;
		@Id
		@Column(secondPrecision = 6)
		OffsetDateTime booked;

		public Booking() {}

		Booking(Long number, OffsetDateTime booked) {
			this.number = number;
			this.booked = booked;
		}
	}
}
