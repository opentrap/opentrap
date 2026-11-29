import opentrap.testkit.Harness;

/**
 * Entry point for the test run.
 *
 * <p>Suites are listed explicitly so the run order is fixed and a missing suite
 * is a compile error rather than a silently skipped file.
 */
public final class RunTests {

    public static void main(String[] args) {
        System.out.println("OpenTRAP tests");
        System.out.println();

        new opentrap.core.ParameterParsingTest().run();
        new opentrap.core.HttpModeTest().run();
        new opentrap.core.UpstreamProxyTest().run();
        new opentrap.core.ScopeDisplayTest().run();
        new opentrap.core.ScopePrefixTest().run();
        new opentrap.core.ScopeUrlRegexTest().run();
        new opentrap.core.MessageStoreCapTest().run();
        new opentrap.core.ProjectStoreTest().run();
        new opentrap.core.MessageStoreDiskTest().run();
        new opentrap.core.WebSocketStoreTest().run();
        new opentrap.session.SessionTest().run();
        new opentrap.intruder.PayloadProcessorTest().run();
        new opentrap.intruder.ResponseGrepTest().run();
        new opentrap.intruder.PayloadGeneratorsTest().run();
        new opentrap.intruder.IntruderOptionsTest().run();
        new opentrap.report.ExportTest().run();
        new opentrap.discovery.DiscoveryTest().run();
        new opentrap.engagement.EngagementToolsTest().run();
        new opentrap.decoder.DecoderTransformsTest().run();
        new opentrap.ui.MessageEditorJsonTest().run();
        new opentrap.core.HttpMessageTitleTest().run();
        new opentrap.csrf.CsrfPocTest().run();
        new opentrap.sequencer.SequencerStatsTest().run();
        new opentrap.sequencer.TokenHandlingTest().run();
        new opentrap.organizer.OrganizerTest().run();
        new opentrap.engine.EngineMappingTest().run();
        new opentrap.proxy.ProxyDefaultsTest().run();
        new opentrap.proxy.ProxyOptionsTest().run();
        new opentrap.proxy.TlsPassThroughTest().run();
        new opentrap.proxy.InterceptExclusionTest().run();
        new opentrap.proxy.WebSocketFrameTest().run();
        new opentrap.proxy.WsMatchReplaceTest().run();
        new opentrap.proxy.HistoryFilterTest().run();
        new opentrap.engine.ScanConfigStoreTest().run();
        new opentrap.ui.SendToComparerTest().run();
        new opentrap.ui.ThemePaletteTest().run();
        new opentrap.ui.EditorKeysTest().run();
        new opentrap.ui.PrettyPrintTest().run();
        new opentrap.target.LinkFinderTest().run();
        new opentrap.intruder.AttackFileTest().run();
        new opentrap.clickjack.ClickjackPocTest().run();
        new opentrap.engagement.SiteMapCompareTest().run();
        new opentrap.ui.TabbedPaneListenerTest().run();
        new opentrap.ui.IssueBadgeTest().run();
        new opentrap.ui.FieldUniformityTest().run();
        new opentrap.ui.SettingsPagesTest().run();
        new opentrap.ui.IssueBurstTest().run();
        new opentrap.dashboard.ScanWizardTest().run();
        new opentrap.core.MessageCharsetTest().run();
        new opentrap.core.BodyEncodingTest().run();
        new opentrap.core.IssueAttributionTest().run();
        new opentrap.collaborator.CollaboratorPayloadTest().run();
        new opentrap.proxy.CertificateModeTest().run();
        new opentrap.proxy.CertificateAuthorityIsolationTest().run();
        new opentrap.ui.ProjectTasksTest().run();
        new opentrap.ui.ProjectSlimTest().run();
        new opentrap.ui.ProjectFileTest().run();
        new opentrap.ui.FormStateTest().run();
        new opentrap.ui.HotkeysTest().run();
        new opentrap.ui.ProjectTrustTest().run();
        new opentrap.ui.AutoBackupTest().run();
        new opentrap.ui.HelpActionsTest().run();
        new opentrap.ui.AdvisoryEvidenceTest().run();
        new opentrap.ui.SearchWindowTest().run();
        new opentrap.proxy.BrowserInstallerTest().run();
        new opentrap.core.TaskScheduleTest().run();
        new opentrap.ui.EditorSearchTest().run();
        new opentrap.target.IssueDefinitionsTest().run();
        new opentrap.intruder.AttackConfigTextTest().run();
        new opentrap.core.HttpClientOptionsTest().run();
        new opentrap.core.TrafficLogTest().run();
        new opentrap.core.RestApiTest().run();
        new opentrap.core.NetworkConfigTest().run();
        new opentrap.core.PlatformAuthTest().run();
        new opentrap.core.LaunchTest().run();
        new opentrap.core.DropOutOfScopeTest().run();

        System.exit(Harness.report());
    }
}
