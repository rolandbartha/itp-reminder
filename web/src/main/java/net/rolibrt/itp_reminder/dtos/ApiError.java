package net.rolibrt.itp_reminder.dtos;

import org.springframework.http.HttpStatus;

/**
 * The body of an error answer of the phone API (/api/**), in place of the HTML error page of the web
 * pages: {"error": "Bad Request", "status": 400}.
 *
 * @param error  what went wrong, in English
 * @param status the HTTP status of the answer
 */
public record ApiError(String error, int status) {

    /** The error with the standard text of the status, for example "Not Found" for 404. */
    public static ApiError of(int status) {
        HttpStatus known = HttpStatus.resolve(status);
        return new ApiError(known != null ? known.getReasonPhrase() : "Error", status);
    }
}
