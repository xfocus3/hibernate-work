package org.hibernate.orm.test.query.hql;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Convert;
import jakarta.persistence.Converter;
import jakarta.persistence.Entity;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;

import org.hibernate.type.TrueFalseConverter;
import org.hibernate.type.YesNoConverter;

import org.hibernate.testing.orm.junit.DomainModel;
import org.hibernate.testing.orm.junit.JiraKey;
import org.hibernate.testing.orm.junit.SessionFactory;
import org.hibernate.testing.orm.junit.SessionFactoryScope;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static jakarta.persistence.EnumType.ORDINAL;
import static jakarta.persistence.EnumType.STRING;
import static org.assertj.core.api.Assertions.assertThat;

@JiraKey("HHH-9871")
@DomainModel(annotatedClasses = RepeatedParameterMappingTest.Item.class)
@SessionFactory
class RepeatedParameterMappingTest {

	@BeforeEach
	void prepare(SessionFactoryScope scope) {
		scope.getSessionFactory().getSchemaManager().truncateMappedObjects();
		scope.inTransaction( session -> {
			session.persist( new Item( 1, "one", "two", Kind.A, Kind.B, true ) );
			session.persist( new Item( 2, "two", "one", Kind.B, Kind.A, false ) );
		} );
	}

	@ParameterizedTest
	@ValueSource(strings = {
			"converted = :v or plain = :v",
			"plain = :v or converted = :v",
			"lower(plain) = :v or converted = :v",
			"converted = :v or lower(plain) = :v",
			"converted = :v or plain = :v or converted = :v",
			"plain = :v or converted = :v or plain = :v",
			"lower(plain) = :v or converted = :v or upper(plain) = :v"
	})
	void convertedAndPlain(String predicate, SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final var query = session.createSelectionQuery( "select id from ParamItem where " + predicate, Integer.class );
			assertThat( query.setParameter( "v", "one" ).getResultList() ).containsExactlyInAnyOrder( 1, 2 );
			assertThat( query.setParameter( "v", "two" ).getResultList() ).containsExactlyInAnyOrder( 1, 2 );
			assertThat( query.setParameter( "v", "missing" ).getResultList() ).isEmpty();
		} );
	}

	@Test
	void separateParameters(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			assertThat( session.createSelectionQuery(
					"select id from ParamItem where converted = :a or plain = :b", Integer.class )
					.setParameter( "a", "one" ).setParameter( "b", "one" ).getResultList() )
					.containsExactlyInAnyOrder( 1, 2 );
		} );
	}

	@Test
	void positionalBooleans(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			assertThat( session.createSelectionQuery(
					"select id from ParamItem where activeFlag = ?1 and enabledFlag = ?1", Integer.class )
					.setParameter( 1, true ).getResultList() ).containsExactly( 1 );
		} );
	}

	@ParameterizedTest
	@ValueSource(strings = { "byName = :k or byNumber = :k", "byNumber = :k or byName = :k" })
	void mixedEnums(String predicate, SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			assertThat( session.createSelectionQuery( "select id from ParamItem where " + predicate, Integer.class )
					.setParameter( "k", Kind.A ).getResultList() ).containsExactlyInAnyOrder( 1, 2 );
		} );
	}

	@ParameterizedTest
	@ValueSource(strings = {
			":v = 'any' or converted = :v",
			"'any' = :v or converted = :v",
			"converted = :v or 'any' = :v",
			"converted = :v or :v = 'any'",
			":v = converted or 'any' = :v"
	})
	void literal(String predicate, SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final var query = session.createSelectionQuery( "select id from ParamItem where " + predicate, Integer.class );
			assertThat( query.setParameter( "v", "any" ).getResultList() ).containsExactlyInAnyOrder( 1, 2 );
			assertThat( query.setParameter( "v", "one" ).getResultList() ).containsExactly( 1 );
			assertThat( query.setParameter( "v", "two" ).getResultList() ).containsExactly( 2 );
		} );
	}

	enum Kind { A, B }

	@Entity(name = "ParamItem")
	static class Item {
		@Id int id;
		@Convert(converter = Prefix.class) String converted;
		String plain;
		@Enumerated(STRING) Kind byName;
		@Enumerated(ORDINAL) Kind byNumber;
		@Convert(converter = TrueFalseConverter.class) boolean activeFlag;
		@Convert(converter = YesNoConverter.class) boolean enabledFlag;

		Item() {
		}

		Item(int id, String converted, String plain, Kind byName, Kind byNumber, boolean flag) {
			this.id = id;
			this.converted = converted;
			this.plain = plain;
			this.byName = byName;
			this.byNumber = byNumber;
			activeFlag = enabledFlag = flag;
		}
	}

	@Converter
	public static class Prefix implements AttributeConverter<String, String> {
		@Override
		public String convertToDatabaseColumn(String value) {
			return value == null ? null : "db:" + value;
		}

		@Override
		public String convertToEntityAttribute(String value) {
			return value == null ? null : value.substring( 3 );
		}
	}
}
