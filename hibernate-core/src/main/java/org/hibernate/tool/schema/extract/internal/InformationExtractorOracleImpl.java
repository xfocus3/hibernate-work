package org.hibernate.tool.schema.extract.internal;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

import jakarta.annotation.Nonnull;
import jakarta.annotation.Nullable;
import org.hibernate.boot.model.naming.Identifier;
import org.hibernate.tool.schema.extract.spi.ExtractionContext;

/**
 * @since 7.2
 */
public class InformationExtractorOracleImpl extends InformationExtractorJdbcDatabaseMetaDataImpl {

	public InformationExtractorOracleImpl(ExtractionContext extractionContext) {
		super( extractionContext );
	}

	@Override
	public @Nullable List<String> getStructAttributeNames(
			@Nullable Identifier catalog, @Nullable Identifier schema, @Nonnull Identifier typeName) {
		// Oracle JDBC does not implement DatabaseMetaData.getAttributes().
		final var context = getExtractionContext();
		try {
			final String owner = schema == null
					? context.getJdbcConnection().getSchema()
					: toMetaDataObjectName( schema );
			return context.getQueryResults(
					"select attr_name from all_type_attrs where owner = ? and type_name = ? order by attr_no",
					new Object[] { owner, toMetaDataObjectName( typeName ) },
					rows -> {
						final List<String> names = new ArrayList<>();
						while ( rows.next() ) {
							names.add( rows.getString( 1 ) );
						}
						return names;
					}
			);
		}
		catch (SQLException e) {
			throw convertSQLException( e, "Could not read attributes of structured type " + typeName );
		}
	}

	@Override
	public boolean supportsBulkPrimaryKeyRetrieval() {
		return true;
	}

	@Override
	public boolean supportsBulkForeignKeyRetrieval() {
		return true;
	}

	// Unfortunately, there is no support for table wildcard for indexes
}
