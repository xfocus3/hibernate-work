package org.hibernate.orm.test.mapping.embeddable;

import java.io.Serializable;

import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Transient;

import org.hibernate.annotations.EmbeddableInstantiator;
import org.hibernate.metamodel.spi.ValueAccess;
import org.hibernate.testing.orm.junit.DomainModel;
import org.hibernate.testing.orm.junit.Jira;
import org.hibernate.testing.orm.junit.SessionFactory;
import org.hibernate.testing.orm.junit.SessionFactoryScope;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

@Jira("https://hibernate.atlassian.net/browse/HHH-15070")
@DomainModel(annotatedClasses = { EmbeddedIdInstantiatorTest.Customer.class, EmbeddedIdInstantiatorTest.Supplier.class, EmbeddedIdInstantiatorTest.Member.class })
@SessionFactory
class EmbeddedIdInstantiatorTest {
	@Test
	void instantiatorOnType(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final var customer = new Customer();
			customer.id = new BusinessId( "C", "original" );
			session.persist( customer );
			session.flush();
			session.clear();
			final var loaded = session.createSelectionQuery( "from Customer", Customer.class ).getSingleResult();
			assertEquals( customer.id, loaded.id );
			assertEquals( "type", loaded.id.source );
		} );
	}

	@Test
	void instantiatorOnAttributeTakesPrecedence(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final var supplier = new Supplier();
			supplier.id = new BusinessId( "S", "original" );
			session.persist( supplier );
			session.flush();
			session.clear();
			final var loaded = session.createSelectionQuery( "from Supplier", Supplier.class ).getSingleResult();
			assertEquals( supplier.id, loaded.id );
			assertEquals( "attribute", loaded.id.source );
		} );
	}

	@Test
	void recordUsesAnnotatedFactory(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final var member = new Member();
			member.id = new RecordId( "R" );
			session.persist( member );
			session.flush();
			session.clear();
			final var loaded = session.createSelectionQuery( "from Member", Member.class ).getSingleResult();
			org.junit.jupiter.api.Assertions.assertSame( RecordFactory.CANONICAL, loaded.id );
		} );
	}

	@Entity(name = "Member")
	@jakarta.persistence.Table(name = "member_with_record_id")
	static class Member {
		@EmbeddedId
		RecordId id;
	}

	@Embeddable
	@EmbeddableInstantiator(RecordFactory.class)
	record RecordId(String code) implements Serializable {
	}

	public static class RecordFactory implements org.hibernate.metamodel.spi.EmbeddableInstantiator {
		static final RecordId CANONICAL = new RecordId( "R" );

		@Override
		public Object instantiate(ValueAccess values) {
			final String code = values.getValue( 0, String.class );
			return CANONICAL.code().equals( code ) ? CANONICAL : new RecordId( code );
		}

		@Override
		public boolean isInstance(Object object) {
			return object instanceof RecordId;
		}

		@Override
		public boolean isSameClass(Object object) {
			return object.getClass() == RecordId.class;
		}
	}

	@Entity(name = "Customer")
	static class Customer {
		@EmbeddedId
		BusinessId id;
	}

	@Entity(name = "Supplier")
	static class Supplier {
		@EmbeddedId
		@EmbeddableInstantiator(AttributeInstantiator.class)
		BusinessId id;
	}

	@Embeddable
	@EmbeddableInstantiator(TypeInstantiator.class)
	static class BusinessId implements Serializable {
		String code;
		@Transient
		String source;

		BusinessId(String code, String source) {
			this.code = code;
			this.source = source;
		}

		@Override
		public boolean equals(Object other) {
			return other instanceof BusinessId id && code.equals( id.code );
		}

		@Override
		public int hashCode() {
			return code.hashCode();
		}
	}

	public static class TypeInstantiator implements org.hibernate.metamodel.spi.EmbeddableInstantiator {
		@Override
		public Object instantiate(ValueAccess values) {
			return new BusinessId( values.getValue( 0, String.class ), "type" );
		}

		@Override
		public boolean isInstance(Object object) {
			return object instanceof BusinessId;
		}

		@Override
		public boolean isSameClass(Object object) {
			return object.getClass() == BusinessId.class;
		}
	}

	public static class AttributeInstantiator extends TypeInstantiator {
		@Override
		public Object instantiate(ValueAccess values) {
			return new BusinessId( values.getValue( 0, String.class ), "attribute" );
		}
	}
}
