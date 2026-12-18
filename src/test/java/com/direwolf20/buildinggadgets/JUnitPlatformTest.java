package com.direwolf20.buildinggadgets;

import org.junit.Assert;
import org.junit.Test;
import org.junit.platform.engine.discovery.DiscoverySelectors;
import org.junit.platform.launcher.Launcher;
import org.junit.platform.launcher.LauncherDiscoveryRequest;
import org.junit.platform.launcher.core.LauncherDiscoveryRequestBuilder;
import org.junit.platform.launcher.core.LauncherFactory;
import org.junit.platform.launcher.listeners.TestExecutionSummary;
import org.junit.platform.launcher.listeners.SummaryGeneratingListener;

import java.util.stream.Collectors;

public class JUnitPlatformTest {

    @Test
    public void runJupiterSuite() {
        LauncherDiscoveryRequest request = LauncherDiscoveryRequestBuilder.request()
                .selectors(DiscoverySelectors.selectPackage("com.direwolf20.buildinggadgets.common.jobs"))
                .build();

        Launcher launcher = LauncherFactory.create();
        SummaryGeneratingListener listener = new SummaryGeneratingListener();
        launcher.registerTestExecutionListeners(listener);
        launcher.execute(request);

        TestExecutionSummary summary = listener.getSummary();
        Assert.assertTrue("Expected JUnit Platform to discover at least one test", summary.getTestsFoundCount() > 0);
        Assert.assertTrue("Expected JUnit Platform to execute at least one test", summary.getTestsSucceededCount() > 0);
        String failures = summary.getFailures().stream()
                .map(failure -> failure.getTestIdentifier().getDisplayName() + ": " + failure.getException())
                .collect(Collectors.joining(System.lineSeparator()));
        Assert.assertEquals("Expected no test failures:" + System.lineSeparator() + failures, 0L, summary.getTestsFailedCount());
    }
}
