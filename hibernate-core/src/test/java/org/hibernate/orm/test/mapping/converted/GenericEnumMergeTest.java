package org.hibernate.orm.test.mapping.converted;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Convert;
import jakarta.persistence.Converter;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import org.hibernate.testing.orm.junit.DomainModel;
import org.hibernate.testing.orm.junit.JiraKey;
import org.hibernate.testing.orm.junit.SessionFactory;
import org.hibernate.testing.orm.junit.SessionFactoryScope;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;

@JiraKey("HHH-19761")
@DomainModel(annotatedClasses = GenericEnumMergeTest.Item.class)
@SessionFactory
class GenericEnumMergeTest {
	enum Color { DEFAULT, RED }
	enum Size { DEFAULT, LARGE }

	static class Token<E extends Enum<E>> {
		E value;

		Token(E value) {
			this.value = value;
		}

		@Override
		public boolean equals(Object other) {
			return other instanceof Token<?> token && value == token.value;
		}

		@Override
		public int hashCode() {
			return value.hashCode();
		}
	}

	@Converter
	public static class ColorConverter implements AttributeConverter<Token<Color>, String> {
		@Override
		public String convertToDatabaseColumn(Token<Color> token) {
			return token == null ? null : token.value.name();
		}

		@Override
		public Token<Color> convertToEntityAttribute(String text) {
			return text == null ? null : new Token<>( Color.valueOf( text ) );
		}
	}

	@Converter
	public static class SizeConverter implements AttributeConverter<Token<Size>, String> {
		@Override
		public String convertToDatabaseColumn(Token<Size> token) {
			return token == null ? null : token.value.name();
		}

		@Override
		public Token<Size> convertToEntityAttribute(String text) {
			return text == null ? null : new Token<>( Size.valueOf( text ) );
		}
	}

	@Entity(name = "Item")
	@Table(name = "generic_merge_item")
	static class Item {
		@Id int id;
		@Convert(converter = ColorConverter.class) Token<Color> itemColor;
		@Convert(converter = SizeConverter.class) Token<Size> itemSize;
	}

	@BeforeEach
	void seed(SessionFactoryScope scope) {
		var item = new Item();
		item.id = 1;
		item.itemColor = new Token<>( Color.DEFAULT );
		item.itemSize = new Token<>( Size.DEFAULT );
		scope.inTransaction( session -> session.persist( item ) );
	}

	@AfterEach
	void cleanup(SessionFactoryScope scope) {
		scope.getSessionFactory().getSchemaManager().truncate();
	}

	@Test
	void managedColor(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			session.find( Item.class, 1 ).itemColor = new Token<>( Color.RED );
		} );
		check( scope, Color.RED, Size.DEFAULT );
	}

	@Test
	void detachedColor(SessionFactoryScope scope) {
		var item = scope.fromSession( session -> session.find( Item.class, 1 ) );
		item.itemColor = new Token<>( Color.RED );
		scope.inTransaction( session -> session.merge( item ) );
		check( scope, Color.RED, Size.DEFAULT );
	}

	@Test
	void managedSize(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			session.find( Item.class, 1 ).itemSize = new Token<>( Size.LARGE );
		} );
		check( scope, Color.DEFAULT, Size.LARGE );
	}

	@Test
	void detachedSize(SessionFactoryScope scope) {
		var item = scope.fromSession( session -> session.find( Item.class, 1 ) );
		item.itemSize = new Token<>( Size.LARGE );
		scope.inTransaction( session -> session.merge( item ) );
		check( scope, Color.DEFAULT, Size.LARGE );
	}

	@Test
	void mergeAndQueryBoth(SessionFactoryScope scope) {
		var item = scope.fromSession( session -> session.find( Item.class, 1 ) );
		item.itemColor = new Token<>( Color.RED );
		item.itemSize = new Token<>( Size.LARGE );
		scope.inTransaction( session -> {
			var managed = session.merge( item );
			assertNotSame( item.itemSize, managed.itemSize );
			assertNotSame( item.itemColor, managed.itemColor );
		} );
		scope.inSession( session -> {
			var match = session.createQuery(
					"select i from Item i where i.itemColor = :color and i.itemSize = :size", Item.class )
					.setParameter( "color", new Token<>( Color.RED ) )
					.setParameter( "size", new Token<>( Size.LARGE ) )
					.getSingleResult();
			assertEquals( 1, match.id );
		} );
	}

	@Test
	void nullThenReassign(SessionFactoryScope scope) {
		var item = scope.fromSession( session -> session.find( Item.class, 1 ) );
		item.itemSize = null;
		scope.inTransaction( session -> session.merge( item ) );
		scope.inSession( session -> {
			assertNull( session.find( Item.class, 1 ).itemSize );
		} );
		item.itemSize = new Token<>( Size.LARGE );
		scope.inTransaction( session -> session.merge( item ) );
		check( scope, Color.DEFAULT, Size.LARGE );
	}

	private void check(SessionFactoryScope scope, Color color, Size size) {
		scope.inSession( session -> {
			var item = session.find( Item.class, 1 );
			assertEquals( color, item.itemColor.value );
			assertEquals( size, item.itemSize.value );
		} );
	}
}
