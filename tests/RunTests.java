import opensuite.testkit.Harness;

/**
 * Entry point for the test run.
 *
 * <p>Suites are listed explicitly so the run order is fixed and a missing suite
 * is a compile error rather than a silently skipped file.
 */
public final class RunTests {

    public static void main(String[] args) {
        System.out.println("Open Suite tests");
        System.out.println();

        new opensuite.core.ParameterParsingTest().run();
        new opensuite.core.SettingsTest().run();
        new opensuite.core.HttpModeTest().run();
        new opensuite.core.UpstreamProxyTest().run();
        new opensuite.core.ScanTaskEventsTest().run();
        new opensuite.core.ScopeDisplayTest().run();
        new opensuite.core.ScopePrefixTest().run();
        new opensuite.core.ScopeUrlRegexTest().run();
        new opensuite.core.MessageStoreCapTest().run();
        new opensuite.core.ProjectStoreTest().run();
        new opensuite.core.ProjectStoreCompressionTest().run();
        new opensuite.core.ProjectObjectFilterTest().run();
        new opensuite.core.MessageStoreDiskTest().run();
        new opensuite.core.WebSocketStoreTest().run();
        new opensuite.session.SessionTest().run();
        new opensuite.intruder.PayloadProcessorTest().run();
        new opensuite.intruder.ResponseGrepTest().run();
        new opensuite.intruder.PayloadGeneratorsTest().run();
        new opensuite.intruder.IntruderOptionsTest().run();
        new opensuite.report.ExportTest().run();
        new opensuite.report.ReportTest().run();
        new opensuite.discovery.DiscoveryTest().run();
        new opensuite.engagement.EngagementToolsTest().run();
        new opensuite.decoder.DecoderTransformsTest().run();
        new opensuite.ui.MessageEditorJsonTest().run();
        new opensuite.ui.EditorMenuTest().run();
        new opensuite.ui.RecentProjectsTest().run();
        new opensuite.core.HttpMessageTitleTest().run();
        new opensuite.csrf.CsrfPocTest().run();
        new opensuite.sequencer.SequencerStatsTest().run();
        new opensuite.sequencer.TokenHandlingTest().run();
        new opensuite.organizer.OrganizerTest().run();
        new opensuite.engine.EngineMappingTest().run();
        new opensuite.proxy.ProxyDefaultsTest().run();
        new opensuite.proxy.ProxyOptionsTest().run();
        new opensuite.proxy.TlsPassThroughTest().run();
        new opensuite.proxy.InterceptExclusionTest().run();
        new opensuite.proxy.WebSocketFrameTest().run();
        new opensuite.proxy.WsMatchReplaceTest().run();
        new opensuite.proxy.HistoryFilterTest().run();
        new opensuite.engine.ScanConfigStoreTest().run();
        new opensuite.engine.CrawlWatchTest().run();
        new opensuite.engine.ScanGateTest().run();
        new opensuite.engine.LoopCheckTest().run();
        new opensuite.core.MemoryUseTest().run();
        new opensuite.core.SiteProgressTest().run();
        new opensuite.engine.AlertFeedTest().run();
        new opensuite.engine.RuleProgressTest().run();
        new opensuite.core.FreezeWatchTest().run();
        new opensuite.oast.CollaboratorServersTest().run();
        new opensuite.dashboard.PageImageTest().run();
        new opensuite.engine.ScanAuthTest().run();
        new opensuite.engine.SeenElsewhereTest().run();
        new opensuite.ui.SendToComparerTest().run();
        new opensuite.ui.ThemePaletteTest().run();
        new opensuite.ui.RestartOptionsTest().run();
        new opensuite.ui.RestartTest().run();
        new opensuite.ui.EditorKeysTest().run();
        new opensuite.ui.PrettyPrintTest().run();
        new opensuite.target.LinkFinderTest().run();
        new opensuite.intruder.AttackFileTest().run();
        new opensuite.intruder.AttackFilterTest().run();
        new opensuite.clickjack.ClickjackPocTest().run();
        new opensuite.engagement.SiteMapCompareTest().run();
        new opensuite.ui.TabbedPaneListenerTest().run();
        new opensuite.ui.IssueBadgeTest().run();
        new opensuite.ui.FieldUniformityTest().run();
        new opensuite.ui.SettingsPagesTest().run();
        new opensuite.ui.IssueBurstTest().run();
        new opensuite.dashboard.ScanWizardTest().run();
        new opensuite.dashboard.LiveViewTest().run();
        new opensuite.core.MessageCharsetTest().run();
        new opensuite.core.BodyEncodingTest().run();
        new opensuite.core.IssueAttributionTest().run();
        new opensuite.collaborator.CollaboratorPayloadTest().run();
        new opensuite.proxy.CertificateModeTest().run();
        new opensuite.proxy.CertificateAuthorityIsolationTest().run();
        new opensuite.ui.ProjectTasksTest().run();
        new opensuite.ui.ProjectSlimTest().run();
        new opensuite.ui.ProjectFileTest().run();
        new opensuite.ui.FormStateTest().run();
        new opensuite.ui.HotkeysTest().run();
        new opensuite.ui.ProjectTrustTest().run();
        new opensuite.ui.AutoBackupTest().run();
        new opensuite.ui.HelpActionsTest().run();
        new opensuite.ui.AdvisoryEvidenceTest().run();
        new opensuite.ui.SearchWindowTest().run();
        new opensuite.core.MigrationTest().run();
        new opensuite.proxy.BrowserInstallerTest().run();
        new opensuite.proxy.StartPageTest().run();
        opensuite.proxy.NewTabPageTest.run();
        new opensuite.core.TaskScheduleTest().run();
        new opensuite.ui.FontSizingTest().run();
        new opensuite.ui.EditorSearchTest().run();
        new opensuite.target.IssueDefinitionsTest().run();
        new opensuite.target.SiteMapDiffTest().run();
        new opensuite.intruder.AttackConfigTextTest().run();
        new opensuite.core.HttpClientOptionsTest().run();
        new opensuite.core.TrafficLogTest().run();
        new opensuite.core.RestApiTest().run();
        new opensuite.core.NetworkConfigTest().run();
        new opensuite.core.PlatformAuthTest().run();
        new opensuite.core.LaunchTest().run();
        new opensuite.core.DropOutOfScopeTest().run();
        new opensuite.core.ClassificationsTest().run();
        new opensuite.ui.RowSelectionTest().run();
        new opensuite.ui.ExitPromptTest().run();
        new opensuite.ui.EvidenceMarkTest().run();
        new opensuite.core.SuiteContextRegistryTest().run();
        new opensuite.extensions.ExtensionLoaderTest().run();
        new opensuite.script.ScriptApiTest().run();
        new opensuite.script.ScriptCompilerTest().run();
        new opensuite.script.ScriptRunnerTest().run();
        new opensuite.script.RequestDiffTest().run();
        new opensuite.script.SamplesTest().run();
        new opensuite.ui.CustomActionRunTest().run();
        new opensuite.extensions.ScriptLibraryCheckTest().run();

        System.exit(Harness.report());
    }
}
