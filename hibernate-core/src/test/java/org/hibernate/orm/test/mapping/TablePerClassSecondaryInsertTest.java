package org.hibernate.orm.test.mapping;

import org.hibernate.MappingException;
import org.hibernate.boot.MetadataSources;

import org.hibernate.testing.orm.junit.JiraKey;
import org.hibernate.testing.util.ServiceRegistryUtil;
import org.junit.jupiter.api.Test;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Inheritance;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.SecondaryTable;

import static jakarta.persistence.InheritanceType.TABLE_PER_CLASS;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@JiraKey("HHH-12676")
class TablePerClassSecondaryInsertTest {
	@Test
	void secondaryTableOnRoot() {
		assertThatThrownBy( () -> buildFactory( Document.class, Book.class ) )
				.isInstanceOf( MappingException.class )
				.hasMessageContaining( "TABLE_PER_CLASS" )
				.hasMessageContaining( "document_info" );
	}

	@Test
	void secondaryTableOnSubclass() {
		assertThatThrownBy( () -> buildFactory( Item.class, Product.class ) )
				.isInstanceOf( MappingException.class )
				.hasMessageContaining( "TABLE_PER_CLASS" )
				.hasMessageContaining( "product_info" );
	}

	@Test
	void rootWithoutSubclasses() {
		buildFactory( Document.class );
	}

	@Test
	void readOnlyColumn() {
		buildFactory( Item.class, ReadOnlyItem.class );
	}

	@Test
	void associationJoinTable() {
		buildFactory( Item.class, LinkedItem.class, Category.class );
	}

	private static void buildFactory(Class<?>... entities) {
		try ( var registry = ServiceRegistryUtil.serviceRegistry() ) {
			final var sources = new MetadataSources( registry );
			for ( var entity : entities ) {
				sources.addAnnotatedClass( entity );
			}
			sources.buildMetadata().buildSessionFactory().close();
		}
	}

	@Entity
	@Inheritance(strategy = TABLE_PER_CLASS)
	@SecondaryTable(name = "document_info")
	static class Document {
		@Id
		long id;
		@Column(table = "document_info")
		String detail;
	}

	@Entity
	static class Book extends Document {
	}

	@Entity
	@Inheritance(strategy = TABLE_PER_CLASS)
	static class Item {
		@Id
		long id;
	}

	@Entity
	@SecondaryTable(name = "product_info")
	static class Product extends Item {
		@Column(table = "product_info")
		String detail;
	}

	@Entity
	@SecondaryTable(name = "item_info")
	static class ReadOnlyItem extends Item {
		@Column(table = "item_info", insertable = false, updatable = false)
		String detail;
	}

	@Entity
	static class LinkedItem extends Item {
		@ManyToOne
		@JoinTable(name = "item_category")
		Category category;
	}

	@Entity
	static class Category {
		@Id
		long id;
	}
}
