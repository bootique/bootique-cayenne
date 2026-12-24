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
package io.bootique.cayenne.v50.junit;

import io.bootique.BQCoreModule;
import io.bootique.BQRuntime;
import io.bootique.Bootique;
import io.bootique.cayenne.v50.junit.persistence.Table1;
import io.bootique.jdbc.junit.derby.DerbyTester;
import io.bootique.junit.BQApp;
import io.bootique.junit.BQTest;
import io.bootique.junit.BQTestScope;
import io.bootique.junit.BQTestTool;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;

@BQTest
public class CayenneTester_StartBeforeTest_MethodIT {

    // JUnit orders the fields by name, so the names within each pair are selected to process DB and Cayenne testers in
    // a different order: if the DB goes first in "a1", "b1", it goes second in "a2", "b2", and vice versa

    @BQTestTool(BQTestScope.TEST_METHOD)
    final DerbyTester a1 = DerbyTester.db();

    @BQTestTool(BQTestScope.TEST_METHOD)
    final CayenneTester b1 = CayenneTester.create().entities(Table1.class);

    @BQApp(value = BQTestScope.TEST_METHOD, skipRun = true)
    final BQRuntime app1 = createApp(a1, b1);

    @BQTestTool(BQTestScope.TEST_METHOD)
    final CayenneTester a2 = CayenneTester.create().entities(Table1.class);

    @BQTestTool(BQTestScope.TEST_METHOD)
    final DerbyTester b2 = DerbyTester.db();

    @BQApp(value = BQTestScope.TEST_METHOD, skipRun = true)
    final BQRuntime app2 = createApp(b2, a2);

    static BQRuntime createApp(DerbyTester db, CayenneTester cayenne) {
        return Bootique
                .app("-c", "classpath:config2.yml")
                .autoLoadModules()
                .module(b -> BQCoreModule.extend(b).addConfig("classpath:test-log.yml"))
                .module(db.moduleWithTestDataSource("db"))
                .module(cayenne.moduleWithTestHooks())
                .createRuntime();
    }

    @RepeatedTest(2)
    @DisplayName("Cayenne must be started after the DB, and the schema must be created before the test")
    public void schemaCreatedBeforeCayenneAccess() {
        checkInsert(a1);
        checkInsert(b2);
    }

    private void checkInsert(DerbyTester db) {
        db.getTable("table1").matcher().assertNoMatches();
        db.getTable("table1").insertColumns("id", "a", "b").values(1, 2, 3).exec();
        db.getTable("table1").matcher().assertOneMatch();
    }
}
