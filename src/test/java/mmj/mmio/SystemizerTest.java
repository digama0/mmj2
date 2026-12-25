package mmj.mmio;

import java.io.IOException;
import java.nio.file.Files;
import java.util.Arrays;

import mmj.gmff.GMFFManager;
import mmj.lang.BookManager;
import mmj.lang.LangConstants;
import mmj.lang.LogicalSystem;
import mmj.lang.Messages;
import mmj.lang.SeqAssigner;
import mmj.verify.VerifyProofs;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import static org.junit.Assert.*;

public class SystemizerTest {
    @Rule
    public TemporaryFolder directory = new TemporaryFolder();

    private Messages messages;
    private LogicalSystem logicalSystem;
    private Systemizer systemizer;

    @Before
    public void setUp() {
        messages = new Messages();
        logicalSystem = new LogicalSystem("|-", "wff",
            new GMFFManager(directory.getRoot(), messages),
            new BookManager(false, "|-"), new SeqAssigner(),
            LangConstants.SYM_TBL_INITIAL_SIZE_DEFAULT,
            LangConstants.STMT_TBL_INITIAL_SIZE_DEFAULT, null, null);
        systemizer = new Systemizer();
        systemizer.init(messages, logicalSystem, 0, null, true, true);
    }

    @Test
    public void repeatedIncludeIsIgnored() throws Exception {
        write("base.mm", "$c |- a $.\nbase $a |- a $.\n");
        write("root.mm", "$[ base.mm $]\n$[ base.mm $]\n"
            + "result $p |- a $= base $.\n");

        loadAndVerify(2);
        assertNotNull(logicalSystem.getStmtTbl().get("result"));
    }

    @Test
    public void commonNestedIncludeIsReadOnce() throws Exception {
        write("base.mm", "$c |- a $.\nbase $a |- a $.\n");
        write("left.mm", "$[ base.mm $]\nleft $p |- a $= base $.\n");
        write("right.mm", "$[ base.mm $]\nright $p |- a $= base $.\n");
        write("root.mm", "$[ left.mm $]\n$[ right.mm $]\n"
            + "result $p |- a $= right $.\n");

        loadAndVerify(4);
        assertNotNull(logicalSystem.getStmtTbl().get("left"));
        assertNotNull(logicalSystem.getStmtTbl().get("right"));
        assertNotNull(logicalSystem.getStmtTbl().get("result"));
    }

    @Test
    public void selfAndTopLevelReferencesAreIgnored() throws Exception {
        write("base.mm", "$[ base.mm $]\n$[ root.mm $]\n"
            + "$c |- a $.\nbase $a |- a $.\n");
        write("root.mm", "$[ root.mm $]\n$[ base.mm $]\n"
            + "result $p |- a $= base $.\n");

        loadAndVerify(2);
        assertNotNull(logicalSystem.getStmtTbl().get("result"));
    }

    @Test
    public void missingIncludeStillReportsError() throws Exception {
        write("root.mm", "$[ missing.mm $]\n$c |- a $.\nbase $a |- a $.\n");
        systemizer.load(directory.getRoot(), "root.mm");
        assertEquals(1, messages.getErrorMessageCnt());
        assertTrue(messages.getErrorMessageArray()[0].contains("E-IO-0102"));
    }

    @Test
    public void repeatedExplicitLoadStillReportsError() throws Exception {
        write("base.mm", "$c |- a $.\nbase $a |- a $.\n");
        write("root.mm", "$[ base.mm $]\nresult $p |- a $= base $.\n");
        loadAndVerify(2);
        MMIOException error = assertThrows(MMIOException.class,
            () -> systemizer.load(directory.getRoot(), "base.mm"));
        assertEquals(MMIOConstants.ERRMSG_LOAD_REQ_FILE_DUP, error.code);
    }

    private void write(String filename, String content) throws IOException {
        Files.writeString(directory.newFile(filename).toPath(), content);
    }

    private void loadAndVerify(int expectedStatements) throws MMIOException {
        systemizer.load(directory.getRoot(), "root.mm");
        assertNoErrors();
        assertEquals(expectedStatements, logicalSystem.getStmtTbl().size());
        new VerifyProofs().verifyAllProofs(messages, logicalSystem.getStmtTbl());
        assertNoErrors();
    }

    private void assertNoErrors() {
        assertEquals(Arrays.toString(Arrays.copyOf(messages.getErrorMessageArray(),
            messages.getErrorMessageCnt())), 0, messages.getErrorMessageCnt());
    }
}
