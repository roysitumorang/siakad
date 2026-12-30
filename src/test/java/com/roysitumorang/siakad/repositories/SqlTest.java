package com.roysitumorang.siakad.repositories;

import com.roysitumorang.siakad.models.Page;
import com.roysitumorang.siakad.models.PageRequest;
import com.roysitumorang.siakad.models.StudentSemester;
import com.roysitumorang.siakad.models.StudyPlan;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SqlTest {
    @Test
    @DisplayName("conditions number their parameters and skip what isn't filtered by")
    void conditions() {
        SqlConditions conditions = new SqlConditions()
                .add("deleted_at IS NULL")
                .addIfPresent("status = ?", null)
                .addIfPresent("room_id = ?", 7)
                .add("score BETWEEN ? AND ?", 1, 2)
                .addKeyword("name", " 50%_a ");
        assertEquals("WHERE deleted_at IS NULL AND room_id = $1 AND score BETWEEN $2 AND $3 AND name LIKE $4",
                conditions.where());
        assertEquals(List.of(7, 1, 2, "%50\\%\\_a%"), Arrays.asList(conditions.parameters()));
        assertEquals("", new SqlConditions().where());
        assertThrows(IllegalArgumentException.class, () -> new SqlConditions().add("a = 1", 5));
    }

    @Test
    @DisplayName("values become what PostgreSQL stores")
    void databaseValues() {
        assertEquals(1_000_000_005L, Database.toDatabaseValue(Instant.ofEpochSecond(1, 5)));
        assertEquals("on_leave", Database.toDatabaseValue(StudentSemester.Status.ON_LEAVE));
        assertNull(Database.toDatabaseValue(null));
        UUID id = UUID.randomUUID();
        assertEquals(List.of(id), Arrays.asList((UUID[]) Database.toDatabaseValue(List.of(id))));
        assertEquals(List.of("draft", "approved"), Arrays.asList(
                (String[]) Database.toDatabaseValue(List.of(StudyPlan.Status.DRAFT, StudyPlan.Status.APPROVED))));
    }

    @Test
    @DisplayName("every migration file has a readable name, its own version and some SQL")
    void migrations() {
        List<Migrator.Migration> migrations = Migrator.readFiles();
        assertEquals("create extensions and collations", migrations.getFirst().description());
        assertEquals(migrations.size(), migrations.stream().map(Migrator.Migration::version).distinct().count());
        assertTrue(migrations.stream().noneMatch(migration -> migration.up().isBlank() || migration.down().isBlank()));
    }

    @Test
    @DisplayName("pages count from 1 and round up")
    void pages() {
        PageRequest request = new PageRequest(3, 10);
        assertEquals(20, request.offset());
        assertEquals(3, Page.of(List.of("a"), 21, request).pages());
        assertEquals(0, Page.of(List.of(), 0, request).pages());
    }
}
