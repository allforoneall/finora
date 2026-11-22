package com.mark1.tax.api;

import com.mark1.tax.account.AccountService;
import com.mark1.tax.account.PasswordPolicy;
import com.mark1.tax.account.PhoneNumbers;
import com.mark1.tax.otp.OtpService;
import com.mark1.tax.security.TooManyRequestsException;
import com.mark1.tax.form16.Form16ParseException;
import com.mark1.tax.form16.Form16PasswordException;
import com.mark1.tax.pan.PanCheckService;
import com.mark1.tax.pincode.PincodeService;
import com.mark1.tax.invoice.InvoiceController;
import com.mark1.tax.profile.ProfileService;
import com.mark1.tax.rules.UnknownTaxYearException;
import com.mark1.tax.training.TrainingStore;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ApiExceptionHandler {

    @ExceptionHandler(Form16PasswordException.class)
    public ResponseEntity<ApiError> password(Form16PasswordException exception) {
        return ResponseEntity.badRequest().body(new ApiError(exception.getMessage(), ApiError.PDF_PASSWORD));
    }

    @ExceptionHandler(Form16ParseException.class)
    public ResponseEntity<ApiError> parse(Form16ParseException exception) {
        return ResponseEntity.unprocessableEntity().body(new ApiError(exception.getMessage()));
    }

    @ExceptionHandler({UnknownTaxYearException.class, ProfileService.ProfileNotFoundException.class,
            InvoiceController.InvoiceNotFoundException.class, AccountService.UserNotFoundException.class,
            TrainingStore.DocumentNotFoundException.class, PincodeService.PincodeNotFoundException.class})
    public ResponseEntity<ApiError> notFound(RuntimeException exception) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(new ApiError(exception.getMessage()));
    }

    @ExceptionHandler(com.mark1.tax.filing.FilingService.FilingInputException.class)
    public ResponseEntity<ApiError> filingInput(RuntimeException exception) {
        return ResponseEntity.badRequest().body(new ApiError(exception.getMessage()));
    }

    @ExceptionHandler(com.mark1.tax.planner.PlannerController.PlannerInputException.class)
    public ResponseEntity<ApiError> plannerInput(RuntimeException exception) {
        return ResponseEntity.badRequest().body(new ApiError(exception.getMessage()));
    }

    @ExceptionHandler(com.mark1.tax.planner.market.AmfiNavService.NavUnavailableException.class)
    public ResponseEntity<ApiError> navDown(RuntimeException exception) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(new ApiError(exception.getMessage()));
    }

    @ExceptionHandler(PincodeService.InvalidPincodeException.class)
    public ResponseEntity<ApiError> badPincode(PincodeService.InvalidPincodeException exception) {
        return ResponseEntity.badRequest().body(new ApiError(exception.getMessage()));
    }

    @ExceptionHandler(PincodeService.PincodeUnavailableException.class)
    public ResponseEntity<ApiError> pincodeDown(PincodeService.PincodeUnavailableException exception) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(new ApiError(exception.getMessage()));
    }

    @ExceptionHandler(PanCheckService.PanRejectedException.class)
    public ResponseEntity<ApiError> panRejected(PanCheckService.PanRejectedException exception) {
        return ResponseEntity.unprocessableEntity().body(new ApiError(exception.getMessage()));
    }

    @ExceptionHandler(AccountService.AccountTakenException.class)
    public ResponseEntity<ApiError> taken(AccountService.AccountTakenException exception) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(new ApiError(exception.getMessage()));
    }

    @ExceptionHandler(AccountService.BadLoginException.class)
    public ResponseEntity<ApiError> badLogin(AccountService.BadLoginException exception) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(new ApiError(exception.getMessage()));
    }

    @ExceptionHandler({PhoneNumbers.InvalidPhoneException.class, PasswordPolicy.WeakPasswordException.class,
            AccountService.WrongPasswordException.class, OtpService.InvalidCodeException.class,
            AccountService.NoDestinationException.class})
    public ResponseEntity<ApiError> badAccountInput(RuntimeException exception) {
        return ResponseEntity.badRequest().body(new ApiError(exception.getMessage()));
    }

    @ExceptionHandler(AccountService.AlreadyVerifiedException.class)
    public ResponseEntity<ApiError> alreadyVerified(AccountService.AlreadyVerifiedException exception) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(new ApiError(exception.getMessage()));
    }

    @ExceptionHandler(OtpService.ChannelUnavailableException.class)
    public ResponseEntity<ApiError> channelUnavailable(OtpService.ChannelUnavailableException exception) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(new ApiError(exception.getMessage()));
    }

    @ExceptionHandler(TooManyRequestsException.class)
    public ResponseEntity<ApiError> tooMany(TooManyRequestsException exception) {
        long seconds = Math.max(1, exception.getRetryAfter().toSeconds());
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).header("Retry-After", Long.toString(seconds))
                .body(new ApiError(exception.getMessage(), ApiError.RATE_LIMITED));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> invalid(MethodArgumentNotValidException exception) {
        String message = exception.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField() + ": " + error.getDefaultMessage())
                .findFirst()
                .orElse("Request is not valid.");
        return ResponseEntity.badRequest().body(new ApiError(message));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiError> badPathValue(MethodArgumentTypeMismatchException exception) {
        return ResponseEntity.badRequest().body(new ApiError("'" + exception.getValue() + "' is not a valid " + exception.getName() + "."));
    }

    @ExceptionHandler(DataAccessResourceFailureException.class)
    public ResponseEntity<ApiError> databaseDown(DataAccessResourceFailureException exception) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(new ApiError("A database is unavailable. Try again shortly."));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiError> unreadable(HttpMessageNotReadableException exception) {
        return ResponseEntity.badRequest().body(new ApiError("Request body could not be read. Check field names, dates (yyyy-mm-dd), and category values."));
    }
}
