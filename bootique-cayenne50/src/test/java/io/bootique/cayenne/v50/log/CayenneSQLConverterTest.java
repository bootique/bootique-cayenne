/*
 * Licensed to ObjectStyle LLC under one
 * or more contributor license agreements.  See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership.  The ObjectStyle LLC licenses
 * this file to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License.  You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */

package io.bootique.cayenne.v50.log;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static io.bootique.cayenne.v50.log.CayenneSQLConverter.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

public class CayenneSQLConverterTest {

    private static String convert(String message) {
        return new CayenneSQLConverter().convert(LOGGER_NAME, message);
    }

    private static String strip(String s) {
        return s.replaceAll("\u001b\\[[0-9;]*m", "");
    }

    private static String s(String style, String text) {
        return style + text + RESET;
    }

    @Test
    public void otherLogger() {
        assertEquals("tx started", new CayenneSQLConverter().convert("other", "tx started"));
        assertEquals("SELECT 1", new CayenneSQLConverter().convert("cayenne-sql.child", "SELECT 1"));
    }

    @Test
    public void select() {
        String in = "SELECT t0.NAME FROM ARTIST t0 WHERE t0.ID = ? | bind:[ID:5] selected:1 time_ms:3";

        String expected = s(KEYWORD, "SELECT") + " t0.NAME " + s(KEYWORD, "FROM") + " ARTIST t0 "
                + s(KEYWORD, "WHERE") + " t0.ID = " + s(PARAM, "?")
                + s(FAINT, " |") + " " + s(FAINT, "bind:") + s(FAINT, "[") + s(FAINT, "ID:") + s(NUMBER, "5") + s(FAINT, "]")
                + " " + s(FAINT, "selected:") + s(BOLD, "1")
                + " " + s(FAINT, "time_ms:") + s(FAINT, "3");

        assertEquals(expected, convert(in));
    }

    @Test
    public void bindingValues() {
        String in = "UPDATE A SET X = ?, Y = ?, Z = ? | bind:['a',NULL,true] updated:1 time_ms:1";
        String out = convert(in);

        assertEquals(in, strip(out));
        assertContains(out, s(STRING, "'a'"));
        assertContains(out, s(NULL, "NULL"));
        assertContains(out, s(NUMBER, "true"));
    }

    @Test
    public void sqlLiterals() {
        String in = "SELECT 'it''s', 42 FROM A t0 WHERE t0.KEY = 1 | selected:1 time_ms:1";
        String out = convert(in);

        assertEquals(in, strip(out));
        assertContains(out, s(STRING, "'it''s'"));
        assertContains(out, s(NUMBER, "42"));

        // qualified column name that happens to be a keyword
        assertContains(out, "t0.KEY");
    }

    @Test
    public void error() {
        String in = "SELECT X FROM A | time_ms:4 error: Table \"A\" not found";
        String out = convert(in);

        assertEquals(in, strip(out));
        assertContains(out, s(ERROR, "error: Table \"A\" not found"));
    }

    @Test
    public void transactions() {
        assertEquals(s(FAINT, "tx started"), convert("tx started"));
        assertEquals(s(FAINT, "tx committed"), convert("tx committed"));
        assertEquals(s(WARN, "tx rolled back"), convert("tx rolled back"));
    }

    @Test
    public void also() {
        assertEquals(s(FAINT, "also ") + s(FAINT, "selected:") + s(BOLD, "3"), convert("also selected:3"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "SELECT t0.NAME FROM ARTIST t0 | selected:0 time_ms:1",
            "INSERT INTO P (A, B) VALUES (?, ?) | bind:[A:1,B:'x'] updated:1 generated:[ID:200] time_ms:2",
            "INSERT INTO P (A) VALUES (?) | bind:[A:1][A:2]..96..[A:99][A:100] updated:100 time_ms:7",
            "INSERT INTO P (A) VALUES (?) | bind:[A:1][A:2] updated:2 generated:[ID:1][ID:2] time_ms:7",
            "SELECT a || b, c | d FROM T | bind:[NAME:'x | selected:1'] selected:1 time_ms:1",
            "SELECT X FROM T WHERE N = 'a | selected:9' | selected:1 time_ms:1",
            "SELECT X\nFROM T\n-- comment | bind:\nWHERE /* note | x */ Y = ? | bind:[Y:<AB12...>] selected:1 time_ms:1",
            "UPDATE T SET N = ? | bind:[N:'O'Brien',M:'a,b]'] updated:1 time_ms:1",
            "SELECT X FROM T | bind:['unterminated",
            "SELECT X FROM T | bind:[",
            "{call P(?)} | bind:[P:1] updated:0 time_ms:1",

            // lines from Cayenne's own SQL logger tests
            "INSERT INTO ARTIST(ARTIST_ID, ARTIST_NAME) VALUES(?, ?) | bind:[ARTIST_ID:200,ARTIST_NAME:'Test'] updated:1",
            "INSERT INTO BINARY_PK_TEST1(BIN_ID, NAME) VALUES(?, ?) | bind:[BIN_ID:0102AB,NAME:'master1'] updated:1",
            "INSERT INTO t(id) VALUES(?) | bind:[id:0]..3..[id:4] updated:5",
            "INSERT INTO table1(id, name) VALUES(?, ?) | bind:[id:3,name:'n3'][id:1,name:'n1']..2..[id:2,name:'n2'] updated:5",
            "SELECT t0.id FROM my_table t0 WHERE t0.user_id = ? | bind:[user_id:15] selected:1",
            "SELECT t0.id FROM my_table t0 WHERE t0.user_id = ? | bind:[user_id:15] time_ms:1000 error: bad column",
            "SELECT t0.id FROM my_table t0 | selected:0",
    })
    public void textIsPreserved(String in) {
        String out = convert(in);
        assertNotEquals(in, out);
        assertEquals(in, strip(out));
    }

    @Test
    public void rawSql() {
        String in = "CREATE SEQUENCE PK_T1 AS BIGINT START WITH 200 INCREMENT BY 20 NO MAXVALUE NO CYCLE";
        String out = convert(in);

        assertEquals(in, strip(out));
        assertContains(out, s(KEYWORD, "CREATE") + " " + s(KEYWORD, "SEQUENCE") + " PK_T1");
        assertContains(out, s(NUMBER, "200"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "VALUES (NEXT VALUE FOR PK_T1)",
            "VALUES (NEXT VALUE FOR \"PK_TABLE1\")",
            "CREATE TABLE \"table1\" (\"id\" INTEGER  NOT NULL, \"name\" VARCHAR (200), PRIMARY KEY (\"id\"))",
            "CREATE TABLE db_entity (id BIGINT  NOT NULL, PRIMARY KEY (id))",
            "  select 1",
    })
    public void rawSql_TextIsPreserved(String in) {
        String out = convert(in);
        assertNotEquals(in, out);
        assertEquals(in, strip(out));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "",
            "some custom message",
            "Selected 5 rows from the cache",
            "a | b",
            "tx started later",
    })
    public void unknownShape(String in) {
        assertEquals(in, convert(in));
    }

    private static void assertContains(String s, String part) {
        if (!s.contains(part)) {
            throw new AssertionError("'" + part + "' not found in '" + s + "'");
        }
    }
}
