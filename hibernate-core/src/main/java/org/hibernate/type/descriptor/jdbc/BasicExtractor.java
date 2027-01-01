package org.hibernate.type.descriptor.jdbc;

import jakarta.annotation.Nonnull;
import jakarta.annotation.Nullable;

import java.io.Serializable;
import java.sql.CallableStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

import org.hibernate.SPI;
import org.hibernate.type.descriptor.JdbcExtractingLogging;
import org.hibernate.type.descriptor.JdbcTypeNameMapper;
import org.hibernate.type.descriptor.ValueExtractor;
import org.hibernate.type.descriptor.WrapperOptions;
import org.hibernate.type.descriptor.java.JavaType;
import org.hibernate.type.descriptor.jdbc.internal.TemporalPreservationGuard;

import static org.hibernate.SPI.Role.IMPLEMENT;
import static org.hibernate.SPI.Role.USE;

/// Convenience base for a [ValueExtractor] which centralizes null handling and
/// JDBC extraction diagnostics. Subclasses implement the result-set, indexed
/// callable, and named callable extraction operations.
///
/// @param <J> the extracted Java value type
/// @author Steve Ebersole
@SPI({ USE, IMPLEMENT })
public abstract class BasicExtractor<J> implements ValueExtractor<J>, Serializable {
	private final JavaType<J> javaType;
	private final JdbcType jdbcType;
	private final boolean temporalPreservationGuarded;
	private final boolean checkNullAfterExtraction;

	/// Create an extractor for the paired Java and JDBC descriptors.
	@SPI(IMPLEMENT)
	public BasicExtractor(JavaType<J> javaType, JdbcType jdbcType) {
		this( javaType, jdbcType, true );
	}

	private BasicExtractor(JavaType<J> javaType, JdbcType jdbcType, boolean checkNullAfterExtraction) {
		this.checkNullAfterExtraction = checkNullAfterExtraction;
		this.javaType = javaType;
		this.jdbcType = jdbcType;
		this.temporalPreservationGuarded = TemporalPreservationGuard.appliesTo( javaType );
	}

	@FunctionalInterface
	interface IndexedGetter<S> extends Serializable {
		Object get(S source, int index) throws SQLException;
	}

	@FunctionalInterface
	interface NamedGetter extends Serializable {
		Object get(CallableStatement statement, String name) throws SQLException;
	}

	// Primitive getters return zero or false for SQL NULL. Check wasNull() before
	// calling the Java type, which might reject that value or do further JDBC work.
	static <J> BasicExtractor<J> forPrimitive(
			JavaType<J> javaType, JdbcType jdbcType,
			IndexedGetter<ResultSet> resultSetGetter,
			IndexedGetter<CallableStatement> indexedGetter,
			NamedGetter namedGetter) {
		return new BasicExtractor<>( javaType, jdbcType, false ) {
			@Override
			protected J doExtract(ResultSet rs, int index, WrapperOptions options) throws SQLException {
				final Object value = resultSetGetter.get( rs, index );
				return rs.wasNull() ? null : getJavaType().wrap( value, options );
			}

			@Override
			protected J doExtract(CallableStatement statement, int index, WrapperOptions options) throws SQLException {
				final Object value = indexedGetter.get( statement, index );
				return statement.wasNull() ? null : getJavaType().wrap( value, options );
			}

			@Override
			protected J doExtract(CallableStatement statement, String name, WrapperOptions options) throws SQLException {
				final Object value = namedGetter.get( statement, name );
				return statement.wasNull() ? null : getJavaType().wrap( value, options );
			}
		};
	}

	public JavaType<J> getJavaType() {
		return javaType;
	}

	public JdbcType getJdbcType() {
		return jdbcType;
	}

	@Override
	@Nullable
	public J extract(@Nonnull ResultSet rs, int paramIndex, @Nonnull WrapperOptions options)
			throws SQLException {
		final J value = doExtract( rs, paramIndex, options );
		if ( value == null || checkNullAfterExtraction && rs.wasNull() ) {
			if ( JdbcExtractingLogging.LOGGER.isTraceEnabled() ) {
				JdbcExtractingLogging.logNullExtracted(
						paramIndex,
						getJdbcType().getDefaultSqlTypeCode()
				);
			}
			return null;
		}
		else {
			if ( temporalPreservationGuarded ) {
				TemporalPreservationGuard.checkExtracted( value, javaType, jdbcType, options );
			}
			if ( JdbcExtractingLogging.LOGGER.isTraceEnabled() ) {
				JdbcExtractingLogging.logExtracted(
						paramIndex,
						getJdbcType().getDefaultSqlTypeCode(),
						getJavaType().extractLoggableRepresentation( value )
				);
			}
			return value;
		}
	}

	/**
	 * Perform the extraction.
	 * <p>
	 * Called from {@link #extract}.  Null checking of the value (as well as consulting {@link ResultSet#wasNull}) is
	 * done there.
	 *
	 * @return The extracted value.
	 *
	 * @throws SQLException Indicates a problem access the result set
	 */
	protected abstract J doExtract(ResultSet rs, int paramIndex, WrapperOptions options)
			throws SQLException;

	@Override
	@Nullable
	public J extract(@Nonnull CallableStatement statement, int paramIndex, @Nonnull WrapperOptions options)
			throws SQLException {
		if ( temporalPreservationGuarded ) {
			TemporalPreservationGuard.rejectCallableOutput( javaType, options );
		}
		final J value = doExtract( statement, paramIndex, options );
		if ( value == null || checkNullAfterExtraction && statement.wasNull() ) {
			if ( JdbcExtractingLogging.LOGGER.isTraceEnabled() ) {
				JdbcExtractingLogging.LOGGER.tracef(
						"extracted procedure output  parameter ([%s] : [%s]) - [null]",
						paramIndex,
						JdbcTypeNameMapper.getTypeName( getJdbcType().getDefaultSqlTypeCode() )
				);
			}
			return null;
		}
		else {
			if ( temporalPreservationGuarded ) {
				TemporalPreservationGuard.checkExtracted( value, javaType, jdbcType, options );
			}
			if ( JdbcExtractingLogging.LOGGER.isTraceEnabled() ) {
				JdbcExtractingLogging.LOGGER.tracef(
						"extracted procedure output  parameter ([%s] : [%s]) - [%s]",
						paramIndex,
						JdbcTypeNameMapper.getTypeName( getJdbcType().getDefaultSqlTypeCode() ),
						getJavaType().extractLoggableRepresentation( value )
				);
			}
			return value;
		}
	}

	/**
	 * Perform the extraction.
	 * <p>
	 * Called from {@link #extract}.  Null checking of the value (as well as consulting {@link ResultSet#wasNull}) is
	 * done there.
	 *
	 * @return The extracted value.
	 *
	 * @throws SQLException Indicates a problem accessing the parameter value
	 */
	protected abstract J doExtract(CallableStatement statement, int index, WrapperOptions options)
			throws SQLException;

	@Override
	@Nullable
	public J extract(@Nonnull CallableStatement statement, @Nonnull String paramName, @Nonnull WrapperOptions options)
			throws SQLException {
		if ( temporalPreservationGuarded ) {
			TemporalPreservationGuard.rejectCallableOutput( javaType, options );
		}
		final J value = doExtract( statement, paramName, options );
		if ( value == null || checkNullAfterExtraction && statement.wasNull() ) {
			if ( JdbcExtractingLogging.LOGGER.isTraceEnabled() ) {
				JdbcExtractingLogging.LOGGER.tracef(
						"extracted named procedure output  parameter ([%s] : [%s]) - [null]",
						paramName,
						JdbcTypeNameMapper.getTypeName( getJdbcType().getDefaultSqlTypeCode() )
				);
			}
			return null;
		}
		else {
			if ( temporalPreservationGuarded ) {
				TemporalPreservationGuard.checkExtracted( value, javaType, jdbcType, options );
			}
			if ( JdbcExtractingLogging.LOGGER.isTraceEnabled() ) {
				JdbcExtractingLogging.LOGGER.tracef(
						"extracted named procedure output  parameter ([%s] : [%s]) - [%s]",
						paramName,
						JdbcTypeNameMapper.getTypeName( getJdbcType().getDefaultSqlTypeCode() ),
						getJavaType().extractLoggableRepresentation( value )
				);
			}
			return value;
		}
	}

	/**
	 * Perform the extraction.
	 * <p>
	 * Called from {@link #extract}.  Null checking of the value (as well as consulting {@link ResultSet#wasNull}) is
	 * done there.
	 *
	 * @param statement The callable statement containing the output parameter
	 * @param name The output parameter name
	 * @param options The binding options
	 *
	 * @return The extracted value.
	 *
	 * @throws SQLException Indicates a problem accessing the parameter value
	 */
	protected abstract J doExtract(CallableStatement statement, String name, WrapperOptions options)
			throws SQLException;
}
