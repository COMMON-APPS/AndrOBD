/*
 * (C) Copyright 2015 by fr3ts0n <erwin.scheuch-heilig@gmx.at>
 *
 * This program is free software; you can redistribute it and/or
 * modify it under the terms of the GNU General Public License as
 * published by the Free Software Foundation; either version 2 of
 * the License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 * You should have received a copy of the GNU General Public License
 * along with this program; if not, write to the Free Software
 * Foundation, Inc., 59 Temple Place, Suite 330, Boston,
 * MA 02111-1307 USA
 */

package com.fr3ts0n.ecu.gui.androbd;

import android.annotation.SuppressLint;
import android.content.Context;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import com.fr3ts0n.ecu.prot.obd.ElmProt;
import com.fr3ts0n.ecu.prot.obd.ObdProt;
import com.fr3ts0n.pvs.PvList;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.text.SimpleDateFormat;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Task to save measurements
 *
 * @author Erwin Scheuch-Heilig
 */
class FileHelper
{
	/** Date Formatter used to generate file name */
	@SuppressLint("SimpleDateFormat")
	private static final SimpleDateFormat dateFmt = new SimpleDateFormat("yyyy.MM.dd-HH.mm.ss");

	private static final Logger log = Logger.getLogger(FileHelper.class.getName());
	
	/** ExecutorService for background operations */
	private static final ExecutorService executor = Executors.newSingleThreadExecutor();
	
	/** Handler for UI thread operations */
	private static final Handler mainHandler = new Handler(Looper.getMainLooper());
	
	private final Context context;
	private final ElmProt elm;

	/**
	 * Initialize static data for static calls
	 *  @param context APP context
	 *
	 */
	FileHelper(Context context)
	{
		this.context = context;
		this.elm = CommService.elm;
	}

	/**
	 * get default path for load/store operation
	 * * path is based on configured <user data location>/<package name>
	 *
	 * @return default path for current app context
	 */
	static String getPath(Context context)
	{
		// generate file name
		return Objects.requireNonNull(context.getExternalFilesDir("")).getPath();
	}

	/**
	 * get filename (w/o extension) based on current date & time
	 *
	 * @return file name
	 */
	static String getFileName()
	{
		return dateFmt.format(System.currentTimeMillis());
	}


	/**
	 * Save all data in a independent thread using modern ExecutorService
	 */
	void saveDataThreaded()
	{
		// generate file name
		File directory = context.getExternalFilesDir(null);
		if (directory == null) {
			Toast.makeText(context, R.string.file_error, Toast.LENGTH_LONG).show();
			return;
		}
		File output = new File(directory, getFileName() + ".obd");
		ModernProgressDialog progress = ModernProgressDialog.show(context,
				context.getString(R.string.saving_data), output.getName(), true);
		executor.execute(() -> {
			boolean saved = saveData(output);
			mainHandler.post(() -> {
				progress.dismiss();
				String message = saved ? context.getString(R.string.recording_saved, output.getName())
						: context.getString(R.string.file_error);
				Toast.makeText(context, message, Toast.LENGTH_SHORT).show();
			});
		});
	}

	private boolean saveData(File output)
	{
		boolean updating = ObdItemAdapter.allowDataUpdates;
		ObdItemAdapter.allowDataUpdates = false;
		File temp = new File(output.getParentFile(), output.getName() + ".tmp");
		try {
			if (output.exists()) return false;
			try (ObjectOutputStream stream = new ObjectOutputStream(new FileOutputStream(temp))) {
				stream.writeInt(elm.getService());
				stream.writeObject(ObdProt.PidPvs);
				stream.writeObject(ObdProt.VidPvs);
				stream.writeObject(ObdProt.tCodes);
				stream.writeObject(MainActivity.mPluginPvs);
			}
			if (!temp.renameTo(output)) return false;
			RecordingLibrary.describe(context, output, ObdProt.PidPvs);
			return true;
		} catch (Exception ex) {
			log.log(Level.WARNING, output.getName(), ex);
			return false;
		} finally {
			ObdItemAdapter.allowDataUpdates = updating;
			if (temp.exists() && !temp.delete()) log.warning("Could not remove incomplete recording");
		}
	}

	/**
	 * Load all data in a independent thread using modern ExecutorService
	 * @param uri Uri of file to be loaded
	 */
	synchronized void loadDataThreaded(final Uri uri,
	                                   final Handler reportTo)
	{
		// create progress dialog
		ModernProgressDialog progress = ModernProgressDialog.show(context,
		                               context.getString(R.string.loading_data),
		                               uri.getLastPathSegment(),
		                               true);

		executor.execute(new Runnable() {
			@Override
			public void run() {
				boolean loaded = loadData(uri);
				mainHandler.post(new Runnable() {
					@Override
					public void run() {
						if (progress != null) {
							progress.dismiss();
						}
						reportTo.sendEmptyMessage(loaded ? MainActivity.MESSAGE_FILE_READ : MainActivity.MESSAGE_FILE_FAILED);
					}
				});
			}
		});
	}

	/**
	 * Load data from file into data structures
	 *
	 * @param uri URI of file to be loaded
	 */
	private synchronized boolean loadData(final Uri uri)
	{
		try (InputStream input = context.getContentResolver().openInputStream(uri);
		     ObjectInputStream data = new ObjectInputStream(input))
		{
			int service = data.readInt();
			PvList readings = (PvList) data.readObject();
			PvList vehicle = (PvList) data.readObject();
			PvList codes = (PvList) data.readObject();
			PvList plugins = (PvList) data.readObject();
			if (readings == null || vehicle == null || codes == null || plugins == null) return false;
			// Publish only complete recordings. A partial read must leave the session intact.
			elm.setService(service == 0 ? ObdProt.OBD_SVC_DATA : service, false);
			ObdProt.PidPvs = readings;
			ObdProt.VidPvs = vehicle;
			ObdProt.tCodes = codes;
			MainActivity.mPluginPvs = plugins;
			return true;
		} catch (Exception ex) {
			log.log(Level.WARNING, uri.toString(), ex);
			return false;
		}
	}
}
