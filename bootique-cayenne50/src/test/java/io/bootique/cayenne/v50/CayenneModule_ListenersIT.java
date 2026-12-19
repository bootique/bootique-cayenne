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
import io.bootique.BQModule;
import io.bootique.junit.BQTest;
import io.bootique.junit.BQTestFactory;
import io.bootique.junit.BQTestTool;
import org.apache.cayenne.GenericPersistentObject;
import org.apache.cayenne.ObjectContext;
import org.apache.cayenne.ObjectId;
import org.apache.cayenne.annotation.PostPersist;
import org.apache.cayenne.CayenneRuntime;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@BQTest
public class CayenneModule_ListenersIT {

    @BQTestTool
    final BQTestFactory testFactory = new BQTestFactory();

    private CayenneRuntime runtimeWithListeners(Object... listeners) {

        BQModule listenersModule = (binder) -> {
            CayenneModuleExtender extender = CayenneModule.extend(binder);
            Arrays.asList(listeners).forEach(extender::addListener);
        };

        return testFactory.app("--config=classpath:genericconfig.yml")
                .autoLoadModules()
                .module(b -> BQCoreModule.extend(b).addConfig("classpath:test-log.yml"))
                .module(listenersModule)
                .createRuntime()
                .getInstance(CayenneRuntime.class);
    }

    @Test
    public void listeners() {

        L1 l1 = new L1();

        GenericPersistentObject o1 = new GenericPersistentObject();
        o1.setObjectId(ObjectId.of("T1"));
        o1.writeProperty("name", "n" + 1);

        GenericPersistentObject o2 = new GenericPersistentObject();
        o2.setObjectId(ObjectId.of("T1"));
        o2.writeProperty("name", "n" + 2);

        CayenneRuntime runtime = runtimeWithListeners(l1);
        try {
            ObjectContext c = runtime.newContext();
            c.registerNewObject(o1);
            c.registerNewObject(o2);
            c.commitChanges();

        } finally {
            runtime.shutdown();
        }

        assertEquals(2, l1.postPersisted.size());
        assertTrue(l1.postPersisted.contains(o1));
        assertTrue(l1.postPersisted.contains(o2));
    }

    static class L1 {

        List<Object> postPersisted = new ArrayList<>();

        @PostPersist
        public void postPersist(Object o) {
            postPersisted.add(o);
        }
    }
}


