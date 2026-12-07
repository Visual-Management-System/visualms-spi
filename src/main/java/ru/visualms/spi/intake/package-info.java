/**
 * Data intake (since 1.5): a plugin brings data of an outside system into visualms without the core knowing what the
 * system is.
 * <ol>
 *   <li>The plugin declares {@link ru.visualms.spi.intake.Setting settings} with defaults; an administrator edits them
 *       in the admin panel, per <em>instance</em> (one plugin may be connected several times, e.g. to two
 *       accounting databases).</li>
 *   <li>{@code fetch} reads the source and puts raw records into the core's store: stream, key, JSON
 *       ({@link ru.visualms.spi.intake.RawRecords}). The source is only read, never written to.</li>
 *   <li>{@code translate} turns a raw record into records of the core's <em>targets</em> (an accrual, a payment, a
 *       lease…): the plugin builds the key, the fields, the ordered conditions to find the matching entity of the
 *       core and the references to other records ({@link ru.visualms.spi.intake.Submission}). The plugin never reads
 *       the core's data: the core runs the conditions itself, with the rights of the person who looks.</li>
 *   <li>The core compares a submission with what it has and makes a merge request; a person approves it, or the
 *       client's auto-approval rule does ({@link ru.visualms.spi.intake.Mode}). The entity's own module applies it
 *       with the usual checks, events and audit.</li>
 * </ol>
 * Everything here is plain Java: values are {@code String}, {@code BigDecimal}, {@code LocalDate}, {@code Boolean},
 * {@code Long}, lists and maps of them.
 */
package ru.visualms.spi.intake;
