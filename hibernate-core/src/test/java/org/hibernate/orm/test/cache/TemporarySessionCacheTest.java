package org.hibernate.orm.test.cache;

import java.util.HashSet;
import java.util.Set;

import org.hibernate.Hibernate;
import org.hibernate.TransientObjectException;
import org.hibernate.annotations.Cache;
import org.hibernate.cfg.AvailableSettings;
import org.hibernate.engine.internal.ForeignKeys;
import org.hibernate.engine.spi.SharedSessionContractImplementor;
import org.hibernate.proxy.HibernateProxy;

import org.hibernate.testing.orm.junit.DomainModel;
import org.hibernate.testing.orm.junit.Jira;
import org.hibernate.testing.orm.junit.ServiceRegistry;
import org.hibernate.testing.orm.junit.SessionFactory;
import org.hibernate.testing.orm.junit.SessionFactoryScope;
import org.hibernate.testing.orm.junit.Setting;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Version;

import static jakarta.persistence.FetchType.LAZY;
import static org.hibernate.annotations.CacheConcurrencyStrategy.READ_WRITE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Jira("https://hibernate.atlassian.net/browse/HHH-21571")
@DomainModel(annotatedClasses = {
		TemporarySessionCacheTest.Parent.class,
		TemporarySessionCacheTest.Child.class,
		TemporarySessionCacheTest.Category.class
})
@ServiceRegistry(settings = {
		@Setting(name = AvailableSettings.USE_SECOND_LEVEL_CACHE, value = "true"),
		@Setting(name = AvailableSettings.ENABLE_LAZY_LOAD_NO_TRANS, value = "true")
})
@SessionFactory
public class TemporarySessionCacheTest {
	private Long parentId;
	private Long categoryId;

	@BeforeEach
	void setUp(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final var category = new Category();
			session.persist( category );
			final var child = new Child();
			child.category = category;
			session.persist( child );
			final var parent = new Parent();
			parent.children.add( child );
			session.persist( parent );
			parentId = parent.id;
			categoryId = category.id;
		} );
		scope.getSessionFactory().getCache().evictAllRegions();
	}

	@AfterEach
	void tearDown(SessionFactoryScope scope) {
		scope.getSessionFactory().getSchemaManager().truncate();
	}

	@Test
	void detachedCollection(SessionFactoryScope scope) {
		final var parent = scope.fromTransaction( session -> session.find( Parent.class, parentId ) );
		checkChildren( parent, scope );
	}

	@Test
	void managedCollection(SessionFactoryScope scope) {
		scope.inTransaction( session -> checkChildren( session.find( Parent.class, parentId ), scope ) );
	}

	private void checkChildren(Parent parent, SessionFactoryScope scope) {
		assertFalse( Hibernate.isInitialized( parent.children ) );
		Hibernate.initialize( parent.children );
		assertEquals( 1, parent.children.size() );
		final var child = parent.children.iterator().next();
		assertTrue( scope.getSessionFactory().getCache().containsEntity( Child.class, child.id ) );
		final var initializer = HibernateProxy.extractLazyInitializer( child.category );
		assertNotNull( initializer );
		assertEquals( categoryId, initializer.getInternalIdentifier() );
		assertTrue( initializer.isUninitialized() );
	}

	@Test
	void transientReference(SessionFactoryScope scope) {
		try ( var session = scope.getSessionFactory().openStatelessSession() ) {
			assertThrows( TransientObjectException.class, () -> ForeignKeys.getEntityIdentifierIfNotUnsaved(
					Category.class.getName(), new Category(), (SharedSessionContractImplementor) session ) );
		}
	}

	@Entity(name = "CacheParent")
	public static class Parent {
		@Id @GeneratedValue Long id;
		@OneToMany
		@Cache(usage = READ_WRITE)
		Set<Child> children = new HashSet<>();
	}

	@Entity(name = "CacheChild")
	@Cache(usage = READ_WRITE)
	public static class Child {
		@Id @GeneratedValue Long id;
		@ManyToOne(fetch = LAZY) Category category;
	}

	@Entity(name = "CacheCategory")
	@Cache(usage = READ_WRITE)
	public static class Category {
		@Id @GeneratedValue Long id;
		@Version Long version;
	}
}
