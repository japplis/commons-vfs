/*
 * Licensed to the Apache Software Foundation (ASF) under one or more
 * contributor license agreements.  See the NOTICE file distributed with
 * this work for additional information regarding copyright ownership.
 * The ASF licenses this file to You under the Apache License, Version 2.0
 * (the "License"); you may not use this file except in compliance with
 * the License.  You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.apache.commons.vfs2.provider.ftp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.file.Files;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import org.apache.commons.vfs2.Capability;
import org.apache.commons.vfs2.FileObject;
import org.apache.commons.vfs2.FileSystemException;
import org.apache.commons.vfs2.FileSystemOptions;
import org.apache.commons.vfs2.VfsTestUtils;
import org.apache.commons.vfs2.impl.DefaultFileSystemManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Tests setting the last modified time on FTP files via the {@code MFMT} command.
 */
public class FtpSetLastModifiedTest {

    private static FileSystemOptions createOptions() {
        final FileSystemOptions options = new FileSystemOptions();
        final FtpFileSystemConfigBuilder builder = FtpFileSystemConfigBuilder.getInstance();
        builder.setUserDirIsRoot(options, true);
        builder.setPassiveMode(options, true);
        builder.setConnectTimeout(options, Duration.ofSeconds(10));
        builder.setMdtmLastModifiedTime(options, true);
        return options;
    }

    @BeforeEach
    public void setUp() throws Exception {
        FtpProviderTest.setUpClass(VfsTestUtils.getTestDirectory(), null, null);
    }

    @AfterEach
    public void tearDown() {
        FtpProviderTest.tearDownClass();
    }

    @Test
    public void testSetLastModifiedFile() throws Exception {
        final File ftpHome = new File(VfsTestUtils.getTestDirectory());
        final File tempFile = new File(ftpHome, "set-last-modified-test-file.txt");
        assertTrue(tempFile.createNewFile(), "Temp file should be created");
        try (DefaultFileSystemManager manager = new DefaultFileSystemManager()) {
            manager.addProvider("ftp", new FtpFileProvider());
            manager.init();
            final FileSystemOptions options = createOptions();
            try (FileObject file = manager.resolveFile(FtpProviderTest.getConnectionUri() + "/" + tempFile.getName(), options)) {
                assertTrue(file.getFileSystem().hasCapability(Capability.SET_LAST_MODIFIED_FILE),
                        "FTP file system should advertise SET_LAST_MODIFIED_FILE capability");
                assertTrue(file.exists(), "File should exist on the FTP server");

                // MFMT has 1-second precision (yyyyMMddHHmmss in UTC)
                final long expectedMillis = Instant.now().minus(Duration.ofDays(1)).truncatedTo(ChronoUnit.SECONDS).toEpochMilli();
                file.getContent().setLastModifiedTime(expectedMillis);

                final long diskMillis = Files.getLastModifiedTime(tempFile.toPath()).toMillis();
                assertEquals(expectedMillis, diskMillis, "Underlying file last modified time should match");

                file.refresh();
                assertEquals(expectedMillis, file.getContent().getLastModifiedTime(),
                        "FTP getLastModifiedTime() should return the updated timestamp");
            }
        } finally {
            tempFile.delete();
        }
    }

    @Test
    public void testSetLastModifiedMissingFileThrows() throws Exception {
        try (DefaultFileSystemManager manager = new DefaultFileSystemManager()) {
            manager.addProvider("ftp", new FtpFileProvider());
            manager.init();
            final FileSystemOptions options = createOptions();
            try (FileObject file = manager.resolveFile(FtpProviderTest.getConnectionUri() + "/non-existent-last-modified-file.txt", options)) {
                final long expectedMillis = Instant.now().minus(Duration.ofDays(1)).truncatedTo(ChronoUnit.SECONDS).toEpochMilli();
                assertThrows(FileSystemException.class, () -> file.getContent().setLastModifiedTime(expectedMillis));
            }
        }
    }
}
