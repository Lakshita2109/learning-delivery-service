package com.xebia.lms.learningdelivery.infrastructure.persistence.type;

import org.hibernate.type.descriptor.ValueBinder;
import org.hibernate.type.descriptor.ValueExtractor;
import org.hibernate.type.descriptor.WrapperOptions;
import org.hibernate.type.descriptor.java.JavaType;
import org.hibernate.type.descriptor.jdbc.BasicBinder;
import org.hibernate.type.descriptor.jdbc.BasicExtractor;
import org.hibernate.type.descriptor.jdbc.JdbcType;

import java.sql.*;

/**
 * Hibernate 6 {@link JdbcType} that binds any PostgreSQL native enum column
 * correctly from JPQL named parameters.
 *
 * <h2>Why the previous UserType approach failed</h2>
 * <p>{@code @Type(PostgreSQLEnumType.class)} with {@code getSqlType() = Types.OTHER}
 * causes Hibernate 6 to select its built-in {@code OtherJdbcType} for the field.
 * {@code OtherJdbcType.getBinder()} calls:
 * <pre>st.setObject(index, javaType.unwrap(value, Object.class, options));</pre>
 * — the <em>two-argument</em> {@code setObject} overload with <strong>no type code</strong>.
 * The PostgreSQL JDBC driver receives a plain Java {@link String} and maps it to
 * {@code character varying}, producing:
 * <pre>operator does not exist: lesson_workflow_status = character varying</pre>
 *
 * <h2>Why this approach works</h2>
 * <p>This class overrides {@code doBind} to call:
 * <pre>st.setObject(index, enumValue.name(), Types.OTHER);</pre>
 * — the <em>three-argument</em> form that passes {@code Types.OTHER} explicitly to the
 * PostgreSQL JDBC driver.  The driver then sends the value as an untyped protocol
 * parameter, and PostgreSQL resolves its type from the column declaration via the enum's
 * implicit input function cast ({@code 'APPROVED_SCHEDULED' → lesson_workflow_status}).
 *
 * <p>Extraction uses {@link ResultSet#getString} (never {@code getObject}) so the
 * result is a plain {@link String} that {@code EnumJavaType.wrap()} converts to the
 * enum constant via {@code Enum.valueOf} — no dependency on the PostgreSQL-specific
 * {@code PGobject} class.
 *
 * <h2>Usage on entity fields</h2>
 * <pre>{@code
 * @Enumerated(EnumType.STRING)
 * @org.hibernate.annotations.JdbcType(PostgreSQLEnumJdbcType.class)
 * @Column(name = "workflow_status", nullable = false)
 * private LessonWorkflowStatus workflowStatus;
 * }</pre>
 *
 * <p>{@code @Enumerated(EnumType.STRING)} supplies {@code EnumJavaType} which handles
 * {@code String ↔ Enum} conversion.  {@code @JdbcType} plugs in this class for the
 * JDBC layer.  Together they fix both JPQL parameter binding and ResultSet extraction
 * without any schema change.
 */
public class PostgreSQLEnumJdbcType implements JdbcType {

    /** Shared singleton — this class is stateless. */
    public static final PostgreSQLEnumJdbcType INSTANCE = new PostgreSQLEnumJdbcType();

    // ── JDBC type code ────────────────────────────────────────────────────────

    /**
     * Reports {@link Types#OTHER} so Hibernate knows this is not a standard
     * SQL type.  This code is also the signal to the PostgreSQL JDBC driver when
     * passed to {@code PreparedStatement.setObject}.
     */
    @Override
    public int getJdbcTypeCode() {
        return Types.OTHER;
    }

    // ── Binding (write) ──────────────────────────────────────────────────────

    @Override
    public <X> ValueBinder<X> getBinder(JavaType<X> javaType) {
        return new BasicBinder<>(javaType, this) {

            /**
             * Binds an enum value to a PreparedStatement parameter.
             *
             * <p>Calls the <em>three-argument</em> {@code setObject} overload so the
             * {@code Types.OTHER} type code reaches the PostgreSQL JDBC driver.  The
             * driver then sends an untyped protocol parameter that PostgreSQL resolves
             * against the column's declared enum type — avoiding the
             * {@code operator does not exist} error caused by the two-argument overload.
             */
            @Override
            protected void doBind(PreparedStatement st, X value,
                                   int index, WrapperOptions options) throws SQLException {
                st.setObject(index, toEnumName(value), Types.OTHER);
            }

            /** Callable statement variant — same binding logic. */
            @Override
            protected void doBind(CallableStatement st, X value,
                                   String name, WrapperOptions options) throws SQLException {
                st.setObject(name, toEnumName(value), Types.OTHER);
            }
        };
    }

    // ── Extraction (read) ────────────────────────────────────────────────────

    @Override
    public <X> ValueExtractor<X> getExtractor(JavaType<X> javaType) {
        return new BasicExtractor<>(javaType, this) {

            /**
             * Reads a native enum value from a ResultSet as a plain {@link String}.
             *
             * <p>Uses {@code getString} (not {@code getObject}) so the result is always
             * a {@link String} regardless of the JDBC driver.  {@code EnumJavaType.wrap}
             * converts it to the enum constant via {@code Enum.valueOf}.
             */
            @Override
            protected X doExtract(ResultSet rs, int paramIndex,
                                   WrapperOptions options) throws SQLException {
                String value = rs.getString(paramIndex);
                return value == null ? null : javaType.wrap(value, options);
            }

            @Override
            protected X doExtract(CallableStatement st, int index,
                                   WrapperOptions options) throws SQLException {
                String value = st.getString(index);
                return value == null ? null : javaType.wrap(value, options);
            }

            @Override
            protected X doExtract(CallableStatement st, String name,
                                   WrapperOptions options) throws SQLException {
                String value = st.getString(name);
                return value == null ? null : javaType.wrap(value, options);
            }
        };
    }

    // ── Helper ───────────────────────────────────────────────────────────────

    /**
     * Extracts the enum name string from the value object.
     * Handles Enum instances, pre-converted Strings, and null.
     */
    private String toEnumName(Object value) {
        if (value == null)             return null;
        if (value instanceof Enum<?> e) return e.name();
        if (value instanceof String s)  return s;
        return value.toString();
    }
}
