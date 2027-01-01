package org.hibernate.orm.test.type.descriptor.jdbc;

import java.sql.CallableStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import org.hibernate.type.descriptor.WrapperOptions;
import org.hibernate.type.descriptor.java.IntegerJavaType;
import org.hibernate.type.descriptor.jdbc.BigIntJdbcType;
import org.hibernate.type.descriptor.jdbc.BooleanJdbcType;
import org.hibernate.type.descriptor.jdbc.DoubleJdbcType;
import org.hibernate.type.descriptor.jdbc.FloatJdbcType;
import org.hibernate.type.descriptor.jdbc.IntegerJdbcType;
import org.hibernate.type.descriptor.jdbc.JdbcType;
import org.hibernate.type.descriptor.jdbc.SmallIntJdbcType;
import org.hibernate.type.descriptor.jdbc.TinyIntAsSmallIntJdbcType;
import org.hibernate.type.descriptor.jdbc.TinyIntJdbcType;

import org.hibernate.testing.orm.junit.JiraKey;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@JiraKey("HHH-10117")
class PrimitiveExtractionTest {
	static Stream<Arguments> types() {
		return Stream.of(
				arguments( IntegerJdbcType.INSTANCE, 0 ),
				arguments( BigIntJdbcType.INSTANCE, 0L ),
				arguments( BooleanJdbcType.INSTANCE, false ),
				arguments( SmallIntJdbcType.INSTANCE, (short) 0 ),
				arguments( TinyIntJdbcType.INSTANCE, (byte) 0 ),
				arguments( TinyIntAsSmallIntJdbcType.INSTANCE, (short) 0 ),
				arguments( FloatJdbcType.INSTANCE, 0F ),
				arguments( DoubleJdbcType.INSTANCE, 0D )
		);
	}

	@ParameterizedTest
	@MethodSource("types")
	void extract(JdbcType jdbcType, Object zero) throws SQLException {
		final var javaType = new RecordingJavaType();
		final var extractor = jdbcType.getExtractor( javaType );
		final var options = mock( WrapperOptions.class );
		final var rows = mock( ResultSet.class );
		final var outputs = mock( CallableStatement.class );
		when( rows.wasNull() ).thenReturn( false, true );
		when( outputs.wasNull() ).thenReturn( false, false, true, true );

		assertThat( extractor.extract( rows, 1, options ) ).isEqualTo( 42 );
		assertThat( extractor.extract( outputs, 1, options ) ).isEqualTo( 42 );
		assertThat( extractor.extract( outputs, "p", options ) ).isEqualTo( 42 );
		assertThat( javaType.wrapped ).containsExactly( zero, zero, zero );
		javaType.wrapped.clear();

		assertThat( extractor.extract( rows, 1, options ) ).isNull();
		assertThat( extractor.extract( outputs, 1, options ) ).isNull();
		assertThat( extractor.extract( outputs, "p", options ) ).isNull();
		assertThat( javaType.wrapped ).isEmpty();
	}

	private static class RecordingJavaType extends IntegerJavaType {
		private final List<Object> wrapped = new ArrayList<>();

		@Override
		public <X> Integer wrap(X value, WrapperOptions options) {
			wrapped.add( value );
			return 42;
		}
	}
}
