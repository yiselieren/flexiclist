package com.yiselieren.flexiclist;

import android.app.Activity;
import android.app.AlertDialog;
import android.text.util.Linkify;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

final class LegalDocuments {
    private LegalDocuments() {}

    static void show(Activity activity) {
        List<String> documents = new ArrayList<>(Arrays.asList(
                "legal/Privacy policy.txt",
                "legal/FlexiCList license.txt",
                "legal/Third-party notices.txt"));
        try {
            addLicenses(activity, "legal/licenses", documents);
            addLicenses(activity, "speech/licenses", documents);
        } catch (IOException e) {
            Toast.makeText(activity, R.string.legal_document_error, Toast.LENGTH_SHORT).show();
        }
        String[] titles = new String[documents.size()];
        for (int index = 0; index < titles.length; index++) {
            String path = documents.get(index);
            titles[index] = path.substring(path.lastIndexOf('/') + 1, path.length() - ".txt".length());
        }
        new AlertDialog.Builder(activity)
                .setTitle(R.string.legal_documents)
                .setItems(titles, (dialog, index) -> read(activity, titles[index], documents.get(index)))
                .setPositiveButton(R.string.ok, null)
                .show();
    }

    private static void addLicenses(Activity activity, String directory, List<String> documents)
            throws IOException {
        String[] files = activity.getAssets().list(directory);
        if (files != null) {
            Arrays.sort(files);
            for (String name : files) {
                if (name.endsWith(".txt")) {
                    documents.add(directory + "/" + name);
                }
            }
        }
    }

    private static void read(Activity activity, String title, String path) {
        StringBuilder contents = new StringBuilder();
        boolean privacyPolicy = path.equals("legal/Privacy policy.txt");
        try (BufferedReader reader = Utils.utf8Reader(activity.getAssets().open(path))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (privacyPolicy && (line.startsWith("# ") || line.startsWith("## "))) {
                    line = line.substring(line.indexOf(' ') + 1);
                }
                contents.append(line).append('\n');
            }
        } catch (IOException e) {
            Toast.makeText(activity, R.string.legal_document_error, Toast.LENGTH_SHORT).show();
            return;
        }
        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle(title)
                .setMessage(contents)
                .setPositiveButton(R.string.ok, null)
                .show();
        TextView message = dialog.findViewById(android.R.id.message);
        if (message != null) {
            Linkify.addLinks(message, Linkify.EMAIL_ADDRESSES | Linkify.WEB_URLS);
        }
    }
}
