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

package io.bootique.cayenne.v50;

import io.bootique.BQCoreModule;
import io.bootique.BQRuntime;
import io.bootique.junit.BQTest;
import io.bootique.junit.BQTestFactory;
import io.bootique.junit.BQTestTool;
import org.apache.cayenne.CayenneRuntime;
import org.apache.cayenne.query.ObjectSelect;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Checks that {@link io.bootique.cayenne.v50.log.CayenneSQLConverter} recognizes the SQL logs of this Cayenne version.
 * If it fails after a Cayenne upgrade, the Cayenne SQL logger name or line format must have changed, and the converter
 * needs to be updated.
 */
@BQTest
public class CayenneSqlLogHighlightIT {

    // ANSI styles of SQL keywords, and of the dimmed separator between the SQL and the bindings / stats
    private static final String KEYWORD = "\u001b[1;34m";
    private static final String FAINT = "\u001b[2m";

    @BQTestTool
    final BQTestFactory testFactory = new BQTestFactory();

    @Test
    public void sqlIsHighlighted() {

        PrintStream stdout = System.out;
        ByteArrayOutputStream log = new ByteArrayOutputStream();

        BQRuntime app = testFactory.app("-c", "classpath:genericconfig.yml")
                .autoLoadModules()
                .module(b -> BQCoreModule.extend(b).addConfig("classpath:test-log-highlight.yml"))
                .createRuntime();

        System.setOut(new PrintStream(log, true, StandardCharsets.UTF_8));
        try {
            ObjectSelect.dbQuery("T1").select(app.getInstance(CayenneRuntime.class).newContext());
        } finally {
            // stops the async appender, flushing the log
            app.shutdown();
            System.setOut(stdout);
        }

        List<String> lines = log.toString(StandardCharsets.UTF_8).lines().toList();
        String select = lines.stream()
                .filter(l -> l.replaceAll("\u001b\\[[0-9;]*m", "").startsWith("SELECT id, name FROM T1"))
                .findFirst()
                .orElseThrow(() -> new AssertionError("No SELECT logged: " + lines));

        assertTrue(select.startsWith(KEYWORD + "SELECT"), () -> "SQL keywords not highlighted: " + select);
        assertTrue(select.contains(FAINT + " |"), () -> "Cayenne SQL log line format not recognized: " + select);
        assertTrue(select.contains(FAINT + "selected:"), () -> "Cayenne SQL log line format not recognized: " + select);
    }
}
