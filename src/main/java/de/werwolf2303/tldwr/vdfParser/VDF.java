package de.werwolf2303.tldwr.vdfParser;

/**
 * The MIT License (MIT)
 *
 * Copyright (c) 2014 nosoop
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in
 * all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 *
 */

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonSyntaxException;
import java.util.*;

/**
 * Provides static methods to convert a file from the Valve Data Format (VDF) to
 * an equivalent JSON representation using GSON.
 *
 * Support is basic and disgusting. It also makes certain assumptions of the
 * file (e.g., it assumes every odd-numbered string is a key, while the string
 * to its right is its corresponding value.
 *
 * @author nosoop < nosoop at users.noreply.github.com >
 * Converted to GSON
 */
public class VDF {

    /**
     * Opening brace character. Used to signal the start of a nested KeyValue
     * set.
     */
    public static final char L_BRACE = '{';
    /**
     * Closing brace character. Used to signal the end of a nested KeyValue set.
     */
    public static final char R_BRACE = '}';
    /**
     * Forward slash character. Used in C++ styled comments.
     */
    public static final char SLASH = '/';
    /**
     * Backward slash character. Used to escape strings.
     */
    public static final char BACK_SLASH = '\\';
    /**
     * Quote character. Used to signal the start of a String (key or value).
     */
    public static final char QUOTE = '"';
    /**
     * Newline character. Essentially whitespace, but we need it when we're
     * skipping C++ styled comments.
     */
    public static final char NEWLINE = '\n';

    /**
     * Simple tokenizer for VDF parsing
     */
    private static class VDFTokenizer {
        private String input;
        private int pos = 0;

        public VDFTokenizer(String input) {
            this.input = input;
        }

        public boolean hasMore() {
            return pos < input.length();
        }

        public char next() {
            return input.charAt(pos++);
        }

        public char peek() {
            if (pos < input.length()) {
                return input.charAt(pos);
            }
            return '\0';
        }

        public char nextClean() {
            while (hasMore()) {
                char c = next();
                if (c > ' ') {
                    return c;
                }
            }
            return '\0';
        }

        public String nextString(char delimiter) throws JsonSyntaxException {
            StringBuilder sb = new StringBuilder();
            while (hasMore()) {
                char c = next();
                if (c == delimiter) {
                    return sb.toString();
                } else if (c == BACK_SLASH) {
                    if (hasMore()) {
                        char escaped = next();
                        switch (escaped) {
                            case 'n':
                                sb.append('\n');
                                break;
                            case 't':
                                sb.append('\t');
                                break;
                            case '\\':
                            case '\"':
                                sb.append(escaped);
                                break;
                            default:
                                throw new JsonSyntaxException("Unexpected escape sequence: \\" + escaped);
                        }
                    }
                } else {
                    sb.append(c);
                }
            }
            throw new JsonSyntaxException("Unterminated string");
        }

        public void skipTo(char c) {
            while (hasMore() && next() != c) {
                // continue
            }
        }

        public int getPosition() {
            return pos;
        }
    }

    /**
     * Attempts to convert what is assumed to be a String containing VDF text
     * into the JSON format.
     *
     * @param string Input data, assumed to be in the Valve Data Format.
     * @param convertArrays Whether or not to convert VDF-formatted arrays into
     * JsonArrays.
     * @return A JSON representation of the assumed-VDF data.
     * @throws JsonSyntaxException Parse exception
     */
    public static JsonObject toJsonObject(String string, boolean convertArrays)
            throws JsonSyntaxException {
        return toJsonObject(new VDFTokenizer(string), convertArrays);
    }

    /**
     * Attempts to convert what is assumed to be a VDFTokenizer containing
     * VDF text into the JSON format.
     *
     * @param tokenizer A VDFTokenizer instantiated with VDF data.
     * @param convertArrays Whether or not to convert VDF-formatted arrays into
     * JsonArrays.
     * @return A JSON representation of the assumed-VDF data.
     * @throws JsonSyntaxException Parse exception
     */
    private static JsonObject toJsonObject(VDFTokenizer tokenizer, boolean convertArrays)
            throws JsonSyntaxException {
        JsonObject jo = new JsonObject();

        while (tokenizer.hasMore()) {
            char c = tokenizer.nextClean();

            switch (c) {
                case QUOTE:
                    // Case that it is a String key, expect its value next.
                    String key = tokenizer.nextString(QUOTE);

                    char ctl = tokenizer.nextClean();
                    if (ctl == SLASH) {
                        if (tokenizer.peek() == SLASH) {
                            tokenizer.next(); // consume second slash
                            // Comment -- ignore the rest of the line.
                            tokenizer.skipTo(NEWLINE);
                            ctl = tokenizer.nextClean();
                        }
                    }

                    // Case that the next thing is another String value; add.
                    if (ctl == QUOTE) {
                        String value = getVDFValue(tokenizer, QUOTE);
                        jo.addProperty(key, value);
                    } // Or a nested KeyValue pair. Parse then add.
                    else if (ctl == L_BRACE) {
                        jo.add(key, toJsonObject(tokenizer, convertArrays));
                    }

                    break;
                case R_BRACE:
                    // Case that we are done parsing this KeyValue collection.
                    // Return it (back to the calling toJsonObject() method).
                    return jo;
                case '\0':
                    // Disregard null character.
                    break;
                case SLASH:
                    if (tokenizer.peek() == SLASH) {
                        tokenizer.next(); // consume second slash
                        // It's a comment. Skip to the next line.
                        tokenizer.skipTo(NEWLINE);
                        break;
                    }
                default:
                    String fmtError = "Unexpected character '%s'";
                    throw new JsonSyntaxException(String.format(fmtError, c));
            }
        }

        if (convertArrays) {
            return convertVDFArrays(jo);
        }

        return jo;
    }

    /**
     * Utility method to parse a VDF value.
     *
     * @param tokenizer The VDFTokenizer to use.
     * @param delimiter The character that signals the end of the value.
     * @return String extracted from the tokenizer's current position up to the delimiter, with certain characters escaped.
     * @throws JsonSyntaxException
     */
    private static String getVDFValue(VDFTokenizer tokenizer, final char delimiter)
            throws JsonSyntaxException {
        StringBuilder sb = new StringBuilder();

        while (tokenizer.hasMore()) {
            char c = tokenizer.next();
            switch (c) {
                case BACK_SLASH:
                    // Unescape character.
                    // -- Allowed Escape sequences are \n, \t, \\, and \".
                    if (tokenizer.hasMore()) {
                        char u = tokenizer.next();
                        switch (u) {
                            case 'n':
                                sb.append('\n');
                                break;
                            case 't':
                                sb.append('\t');
                                break;
                            case '\\':
                            case '\"':
                                sb.append(u);
                                break;
                            default:
                                String fmtError = "Unexpected escape sequence \"\\%s\"";
                                throw new JsonSyntaxException(String.format(fmtError, u));
                        }
                    }
                    break;
                default:
                    // Return the string if the tokenizer hit the delimiter.
                    // (If it was escaped, it was handled in the previous case.)
                    if (c == delimiter) {
                        return sb.toString();
                    } // Otherwise, append it to the string.
                    else {
                        sb.append(c);
                    }
            }
        }

        return sb.toString();
    }

    /**
     * Recursively searches for JsonObjects, checking if they should be
     * formatted as arrays, then converted.
     *
     * @param object An input JsonObject converted from VDF.
     * @return JsonObject containing the input JsonObject with objects changed
     * to arrays where applicable.
     * @throws JsonSyntaxException
     */
    private static JsonObject convertVDFArrays(JsonObject object) throws JsonSyntaxException {
        JsonObject resp = new JsonObject();

        if (object.keySet().isEmpty()) {
            return resp;
        }

        for (String name : object.keySet()) {
            JsonElement element = object.get(name);

            if (element != null && element.isJsonObject()) {
                JsonObject thing = element.getAsJsonObject();

                // Note: Empty JsonObjects are also treated as arrays.
                if (containsVDFArray(thing)) {
                    List<String> sortingKeys = new ArrayList<>(thing.keySet());

                    Collections.sort(sortingKeys, new Comparator<String>() {
                        // Integers-as-strings comparator.
                        @Override
                        public int compare(String t, String t1) {
                            int i = Integer.parseInt(t);
                            int i1 = Integer.parseInt(t1);
                            return i - i1;
                        }
                    });

                    JsonArray sortedObjects = new JsonArray();

                    if (!sortingKeys.isEmpty()) {
                        for (String key : sortingKeys) {
                            JsonObject arrayObject = thing.getAsJsonObject(key);
                            sortedObjects.add(convertVDFArrays(arrayObject));
                        }

                        /**
                         * If this JsonObject represents a non-empty array in
                         * VDF format, convert it to a JsonArray.
                         */
                        resp.add(name, sortedObjects);
                    } else {
                        /**
                         * If this JsonObject represents an empty array, give it
                         * an empty JsonArray.
                         */
                        resp.add(name, new JsonArray());
                    }
                } else {
                    /**
                     * If this JsonObject is not a VDF array, see if its values
                     * are before adding.
                     */
                    resp.add(name, convertVDFArrays(thing));
                }
            } else {
                /**
                 * It's a plain data value. Add it in.
                 */
                resp.add(name, element);
            }
        }

        /**
         * Return the converted JsonObject.
         */
        return resp;
    }

    /**
     * Checks that a JsonObject converted from a VDF file is an array. If so,
     * the only keys in the JsonObject are a continues set of integers
     * represented by Strings starting from "0". Note that empty JsonObjects are
     * also treated as arrays.
     *
     * @param object The JsonObject to check for a VDF-formatted array.
     * @return Whether or not the JsonObject is a VDF-formatted array.
     */
    private static boolean containsVDFArray(JsonObject object) {
        int indices = object.size();

        if (indices == 0) {
            return true; // Empty objects are treated as arrays
        }

        int[] index = new int[indices];

        for (int i = 0; i < indices; i++) {
            index[i] = -1;
        }

        /**
         * Fail if we encounter a non-integer, if a value isn't a JsonObject,
         * or if the key is a number that is larger than the size of the array
         * (meaning we're missing a value).
         */
        for (String name : object.keySet()) {
            JsonElement element = object.get(name);

            if (element == null || !element.isJsonObject()) {
                return false;
            }

            try {
                int i = Integer.parseInt(name);

                if (i >= indices) {
                    return false;
                }

                index[i] = i;
            } catch (NumberFormatException e) {
                return false;
            }
        }

        // Fail if we are missing any values (e.g., 0, 1, 2, 3, 4, 5, 7, 8, 9).
        for (int i = 0; i < indices; i++) {
            if (index[i] != i) {
                return false;
            }
        }

        return true;
    }
}