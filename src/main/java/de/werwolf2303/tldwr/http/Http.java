package de.werwolf2303.tldwr.http;

import com.squareup.okhttp.Request;
import com.squareup.okhttp.Response;
import com.squareup.okhttp.ResponseBody;
import de.werwolf2303.tldwr.PublicValues;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

public class Http {
    /**
     * @return Body of a successful response. Has to be closed by the caller
     * @throws IOException Also thrown if the server answers with an error status
     */
    public static ResponseBody get(String url) throws IOException {
        return execute(new Request.Builder().url(url).build());
    }

    /**
     * Like {@link #get(String)}, but uncompressed so that the content length is known
     */
    public static ResponseBody getFile(String url) throws IOException {
        return execute(new Request.Builder().url(url).header("Accept-Encoding", "identity").build());
    }

    public static void saveTo(String url, Path target) throws IOException {
        try (ResponseBody body = getFile(url); InputStream in = body.byteStream()) {
            Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static ResponseBody execute(Request request) throws IOException {
        Response response = PublicValues.client.newCall(request).execute();
        if (!response.isSuccessful()) {
            response.body().close();
            throw new IOException("Server returned HTTP response code: " + response.code() + " for URL: " + request.urlString());
        }
        return response.body();
    }
}
