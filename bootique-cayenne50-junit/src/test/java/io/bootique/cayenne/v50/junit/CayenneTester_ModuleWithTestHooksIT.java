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
import io.bootique.cayenne.v50.junit.CayenneTester;
import io.bootique.di.DIRuntimeException;
import io.bootique.junit.BQTest;
import io.bootique.junit.BQTestFactory;
import io.bootique.junit.BQTestTool;
import org.apache.cayenne.CayenneRuntime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

@BQTest
public class CayenneTester_ModuleWithTestHooksIT {

    @BQTestTool
    static final BQTestFactory testFactory = new BQTestFactory();

    @Test
    @DisplayName("Tester should work with BQTestFactory-produced runtimes")
    public void withBQTestFactory() {
        CayenneTester tester = CayenneTester.create();
        BQRuntime runtime = testFactory.app().autoLoadModules().module(b -> BQCoreModule.extend(b).addConfig("classpath:test-log.yml")).module(tester.moduleWithTestHooks()).createRuntime();
        CayenneRuntime cayenneRuntime = runtime.getInstance(CayenneRuntime.class);
        assertSame(cayenneRuntime, tester.getRuntime());
    }

    @Test
    @DisplayName("Reusing tester for multiple runtimes must be disallowed")
    public void disallowMultipleRuntimes() {
        CayenneTester tester = CayenneTester.create();
        testFactory.app().autoLoadModules().module(b -> BQCoreModule.extend(b).addConfig("classpath:test-log.yml")).module(tester.moduleWithTestHooks()).createRuntime();

        assertThrows(DIRuntimeException.class, () ->
                testFactory.app().autoLoadModules().module(b -> BQCoreModule.extend(b).addConfig("classpath:test-log.yml")).module(tester.moduleWithTestHooks()).createRuntime());
    }
}
