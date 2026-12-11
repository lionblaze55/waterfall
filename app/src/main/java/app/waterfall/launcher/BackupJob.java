/*
 * Waterfall Launcher
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package app.waterfall.launcher;

import android.app.job.JobParameters;
import android.app.job.JobService;

/** Runs a scheduled automatic backup off the main thread. */
public class BackupJob extends JobService {
    @Override
    public boolean onStartJob(final JobParameters params) {
        final WaterfallApp app = WaterfallApp.self;
        app.io.execute(new Runnable() {
            @Override
            public void run() {
                AutoBackup.run(app, app.prefs, false);
                jobFinished(params, false);
            }
        });
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        return true; // try again later
    }
}
