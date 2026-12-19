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
import io.bootique.junit.BQTestTool;
import org.apache.cayenne.ObjectContext;
import org.apache.cayenne.CayenneRuntime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;

@BQTest
public class CayenneTester_IndirectRuntimeAccessIT {

    @BQTestTool
    static final DerbyTester db = DerbyTester.db();

    @BQTestTool
    static final CayenneTester cayenne = CayenneTester
            .create()
            .entities(Table1.class)
            .deleteBeforeEachTest();

    @BQApp(skipRun = true)
    static final BQRuntime app = Bootique
            .app("-c", "classpath:config2.yml")
            .autoLoadModules()
            .module(b -> BQCoreModule.extend(b).addConfig("classpath:test-log.yml"))
            .module(db.moduleWithTestDataSource("db"))
            .module(cayenne.moduleWithTestHooks())
            .createRuntime();


    @RepeatedTest(2)
    @DisplayName("Eager init of BQRuntime must work without calling 'CayenneTester.getRuntime()'")
    public void dbAccess() {

        // schema is only created after the first access to CayenneRuntime
        app.getInstance(CayenneRuntime.class);
        db.getTable("table1").matcher().assertNoMatches();

        ObjectContext context = app.getInstance(CayenneRuntime.class).newContext();
        Table1 t1 = context.newObject(Table1.class);
        t1.setA(5L);
        t1.setB(6L);

        context.commitChanges();

        db.getTable("table1").matcher().assertMatches(1);
    }
}
