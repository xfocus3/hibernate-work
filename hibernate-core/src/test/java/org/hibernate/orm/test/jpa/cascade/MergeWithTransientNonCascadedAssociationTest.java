package org.hibernate.orm.test.jpa.cascade;

import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;

import org.hibernate.engine.spi.SessionFactoryImplementor;

import org.hibernate.testing.orm.junit.Setting;
import org.hibernate.testing.orm.junit.Jpa;
import org.hibernate.testing.orm.junit.EntityManagerFactoryScope;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;

import static org.hibernate.cfg.PersistenceSettings.UNOWNED_ASSOCIATION_TRANSIENT_CHECK;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * @author Steve Ebersole
 */
@Jpa(annotatedClasses = {MergeWithTransientNonCascadedAssociationTest.Person.class,
						MergeWithTransientNonCascadedAssociationTest.Address.class})
public class MergeWithTransientNonCascadedAssociationTest {

	@AfterAll
	public void tearDown(EntityManagerFactoryScope scope) {
		scope.inTransaction(
				entityManager -> entityManager.createQuery( "delete from Person" ).executeUpdate()
		);
	}

	@Test
	public void testMergeWithTransientNonCascadedAssociation(EntityManagerFactoryScope scope) {
		Person person = new Person();
		scope.inTransaction(
				entityManager -> {
					entityManager.persist( person );
				}
		);

		person.address = new Address();

		scope.inEntityManager(
				entityManager -> {
					entityManager.getTransaction().begin();
					entityManager.merge( person );
					try {
						entityManager.flush();
						fail( "Expecting IllegalStateException" );
					}
					catch (IllegalStateException ise) {
						// expected...
						entityManager.getTransaction().rollback();
					}
				}
		);
	}

	@Test
	void transientOwnedElement(EntityManagerFactoryScope scope) {
		mergeCollection( scope, false, false );
	}

	@Test
	void transientInverseElement(EntityManagerFactoryScope scope) {
		mergeCollection( scope, true, false );
	}

	@Test
	void persistentInverseElement(EntityManagerFactoryScope scope) {
		mergeCollection( scope, true, true );
	}

	@Test
	void removedInverseElement(EntityManagerFactoryScope scope) {
		final var person = new Person();
		final var child = new Address();
		scope.inTransaction( em -> {
			em.persist( person );
			child.person = person;
			em.persist( child );
		} );
		scope.inTransaction( em -> {
			final var loaded = em.find( Person.class, person.id );
			assertEquals( 1, loaded.inverse.size() );
			em.remove( loaded.inverse.get( 0 ) );
			em.flush();
		} );
	}

	private void mergeCollection(EntityManagerFactoryScope scope, boolean inverse, boolean existing) {
		final var person = new Person();
		final var child = new Address();
		scope.inTransaction( em -> {
			em.persist( person );
			if ( existing ) {
				em.persist( child );
			}
		} );
		if ( inverse ) {
			child.person = person;
			person.inverse.add( child );
		}
		else {
			person.owned.add( child );
		}
		scope.inEntityManager( em -> {
			em.getTransaction().begin();
			try {
				assertTrue( em.getEntityManagerFactory().unwrap( SessionFactoryImplementor.class )
						.getSessionFactoryOptions().isUnownedAssociationTransientCheck() );
				final var copy = em.merge( person );
				assertEquals( 1, ( inverse ? copy.inverse : copy.owned ).size() );
				if ( existing ) {
					em.flush();
				}
				else {
					assertThrows( IllegalStateException.class, em::flush );
				}
			}
			finally {
				em.getTransaction().rollback();
			}
		} );
	}

	@Entity(name = "Person")
	public static class Person {
		@Id
		@GeneratedValue
		private Integer id;
		@ManyToOne
		private Address address;
		@OneToMany(mappedBy = "person")
		List<Address> inverse = new ArrayList<>();
		@OneToMany
		private List<Address> owned = new ArrayList<>();

		public Person() {
		}
	}

	@Entity(name = "Address")
	public static class Address {
		@Id
		@GeneratedValue
		private Integer id;
		@ManyToOne
		Person person;
	}
}

@Jpa(annotatedClasses = {MergeWithTransientNonCascadedAssociationTest.Person.class,
		MergeWithTransientNonCascadedAssociationTest.Address.class},
		integrationSettings = @Setting(name = UNOWNED_ASSOCIATION_TRANSIENT_CHECK, value = "false"))
class NonStrictInverseCollectionTest {
	@Test
	void nonStrictInverseElement(EntityManagerFactoryScope scope) {
		final var person = new MergeWithTransientNonCascadedAssociationTest.Person();
		scope.inTransaction( em -> em.persist( person ) );
		final var child = new MergeWithTransientNonCascadedAssociationTest.Address();
		child.person = person;
		person.inverse.add( child );
		scope.inTransaction( em -> {
			assertFalse( em.getEntityManagerFactory().unwrap( SessionFactoryImplementor.class )
					.getSessionFactoryOptions().isUnownedAssociationTransientCheck() );
			em.merge( person );
			em.flush();
		} );
	}
}
