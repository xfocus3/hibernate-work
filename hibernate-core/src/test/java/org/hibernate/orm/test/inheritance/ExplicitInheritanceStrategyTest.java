package org.hibernate.orm.test.inheritance;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Inheritance;
import jakarta.persistence.MappedSuperclass;

import org.hibernate.AnnotationException;
import org.hibernate.boot.MetadataSources;
import org.hibernate.mapping.JoinedSubclass;
import org.hibernate.testing.orm.junit.JiraKey;
import org.hibernate.testing.orm.junit.ServiceRegistry;
import org.hibernate.testing.orm.junit.ServiceRegistryScope;
import org.junit.jupiter.api.Test;

import static jakarta.persistence.InheritanceType.JOINED;
import static jakarta.persistence.InheritanceType.SINGLE_TABLE;
import static jakarta.persistence.InheritanceType.TABLE_PER_CLASS;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@JiraKey("HHH-20416")
@ServiceRegistry
class ExplicitInheritanceStrategyTest {
	@Test
	void explicitSingleTableBelowJoinedRoot(ServiceRegistryScope scope) {
		var sources = employees( scope )
				.addAnnotatedClass( CompanyEmployee.class )
				.addAnnotatedClass( FullTimeEmployee.class );
		var error = assertThrows( AnnotationException.class, sources::buildMetadata );
		assertTrue( error.getMessage().contains( CompanyEmployee.class.getName() ) );
	}

	@Test
	void explicitSingleTableBelowTablePerClassRoot(ServiceRegistryScope scope) {
		var sources = new MetadataSources( scope.getRegistry() )
				.addAnnotatedClass( Person.class )
				.addAnnotatedClass( Student.class );
		var error = assertThrows( AnnotationException.class, sources::buildMetadata );
		assertTrue( error.getMessage().contains( Student.class.getName() ) );
	}

	@Test
	void implicitStrategyInheritsJoined(ServiceRegistryScope scope) {
		var metadata = employees( scope )
				.addAnnotatedClass( ContractEmployee.class )
				.buildMetadata();
		assertInstanceOf( JoinedSubclass.class, metadata.getEntityBinding( ContractEmployee.class.getName() ) );
	}

	@Test
	void joinedBelowSingleTableRoot(ServiceRegistryScope scope) {
		var sources = new MetadataSources( scope.getRegistry() )
				.addAnnotatedClass( Customer.class )
				.addAnnotatedClass( BusinessCustomer.class );
		assertThrows( AnnotationException.class, sources::buildMetadata );
	}

	private static MetadataSources employees(ServiceRegistryScope scope) {
		return new MetadataSources( scope.getRegistry() )
				.addAnnotatedClass( Identified.class )
				.addAnnotatedClass( Employee.class );
	}

	@MappedSuperclass
	static class Identified {
		@Id long id;
	}

	@Entity
	@Inheritance(strategy = JOINED)
	static abstract class Employee extends Identified {
	}

	@Entity
	static class ContractEmployee extends Employee {
	}

	@Entity
	@Inheritance(strategy = SINGLE_TABLE)
	static abstract class CompanyEmployee extends Employee {
	}

	@Entity
	static class FullTimeEmployee extends CompanyEmployee {
	}

	@Entity
	@Inheritance(strategy = TABLE_PER_CLASS)
	static class Person {
		@Id long id;
	}

	@Entity
	@Inheritance(strategy = SINGLE_TABLE)
	static class Student extends Person {
	}

	@Entity
	static class Customer {
		@Id long id;
	}

	@Entity
	@Inheritance(strategy = JOINED)
	static class BusinessCustomer extends Customer {
	}
}
