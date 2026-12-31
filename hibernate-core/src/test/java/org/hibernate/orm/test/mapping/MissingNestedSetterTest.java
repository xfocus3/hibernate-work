package org.hibernate.orm.test.mapping;

import org.hibernate.PropertyNotFoundException;
import org.hibernate.annotations.AttributeAccessor;
import org.hibernate.boot.MetadataSources;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;
import org.hibernate.property.access.internal.PropertyAccessStrategyBasicImpl;
import org.hibernate.property.access.spi.PropertyAccess;
import org.hibernate.property.access.spi.PropertyAccessorService;

import org.hibernate.testing.orm.junit.Jira;
import org.junit.jupiter.api.Test;

import jakarta.persistence.Embeddable;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Based on Guillaume Toison's reproducer in hibernate/hibernate-orm#9419.
@Jira("https://hibernate.atlassian.net/browse/HHH-18939")
class MissingNestedSetterTest {
	@Test
	void reportsMissingSetter() {
		BoundedAccess.attempts = 0;
		try ( var registry = new StandardServiceRegistryBuilder().build() ) {
			final var metadata = new MetadataSources( registry ).addAnnotatedClass( Owner.class ).buildMetadata();
			final var failure = assertThrows( PropertyNotFoundException.class, () -> {
				try ( var factory = metadata.buildSessionFactory() ) {
					// Bootstrap should reject the missing setter.
				}
			} );
			assertTrue( failure.getMessage().contains( "nullx" ), failure::getMessage );
		}
	}

	@Test
	void acceptsValidNestedProperty() {
		try ( var registry = new StandardServiceRegistryBuilder().build();
				var factory = new MetadataSources( registry ).addAnnotatedClass( ValidOwner.class )
						.buildMetadata().buildSessionFactory() ) {
			assertTrue( factory.isOpen() );
		}
	}

	static class SixthPropertyLookup extends AssertionError {
		SixthPropertyLookup(String property) {
			super( "Repeated property lookup: " + property );
		}
	}

	public static class BoundedAccess extends PropertyAccessStrategyBasicImpl {
		static int attempts;

		@Override
		public PropertyAccess buildPropertyAccess(
				PropertyAccessorService service, Class<?> type, String property, boolean setterRequired) {
			// Bound the reproducer even when each retry registers a successful to-one callback.
			if ( ++attempts > 5 ) {
				throw new SixthPropertyLookup( property );
			}
			return super.buildPropertyAccess( service, type, property, setterRequired );
		}
	}

	@Entity(name = "SetterOwner")
	public static class Owner {
		@Id
		public Integer getId() { return null; }
		public void setId(Integer id) {}

		@Embedded
		public Component getComponent() { return null; }
		public void setComponent(Component component) {}
	}

	@Embeddable
	public static class Component {
		@ManyToOne
		public Owner getAssociation() { return null; }
		public void setAssociation(Owner owner) {}

		@Embedded
		public Nested getNested() { return null; }
		public void setNested(Nested nested) {}
	}

	@Embeddable
	public static class Nested {
		@AttributeAccessor(strategy = BoundedAccess.class)
		public boolean isNullx() { return false; }
	}

	@Entity(name = "ValidSetterOwner")
	public static class ValidOwner {
		@Id
		public Integer getId() { return null; }
		public void setId(Integer id) {}

		@Embedded
		public ValidComponent getComponent() { return null; }
		public void setComponent(ValidComponent component) {}
	}

	@Embeddable
	public static class ValidComponent {
		@ManyToOne
		public ValidOwner getAssociation() { return null; }
		public void setAssociation(ValidOwner owner) {}

		@Embedded
		public ValidNested getNested() { return null; }
		public void setNested(ValidNested nested) {}
	}

	@Embeddable
	public static class ValidNested {
		public boolean isNullx() { return false; }
		public void setNullx(boolean value) {}
	}
}
