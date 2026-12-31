package com.friendlyeshop.account.exception;

import com.friendlyeshop.account.model.dto.out.ErrorResponse;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

@RestControllerAdvice
public class GlobalExceptionHandler {
    static final String VALIDATION_ERROR = "VALIDATION_ERROR";

    static final String STORAGE_UNAVAILABLE = "STORAGE_UNAVAILABLE";

    static final String EMAIL_ALREADY_EXISTS = "EMAIL_ALREADY_EXISTS";

    static final String INVALID_CREDENTIALS = "INVALID_CREDENTIALS";

    static final String EMAIL_NOT_VERIFIED = "EMAIL_NOT_VERIFIED";

    static final String INVALID_TOKEN = "INVALID_TOKEN";

    static final String EXPIRED_TOKEN = "EXPIRED_TOKEN";

    static final String ACCOUNT_NOT_FOUND = "ACCOUNT_NOT_FOUND";

    static final String OUTBOX_UNAVAILABLE = "OUTBOX_UNAVAILABLE";

    static final String LOGO_TOO_LARGE_MESSAGE = "El logo no puede superar los 10 MB.";

    static final String UNREADABLE_BODY_MESSAGE = "La solicitud no es válida.";

    @ExceptionHandler(NotAuthenticatedException.class)
    @ResponseStatus(HttpStatus.UNAUTHORIZED)
    public ErrorResponse handleNotAuthenticated(NotAuthenticatedException exception) {
        return ErrorResponse.from(NotAuthenticatedException.ERROR_CODE, exception.getMessage());
    }

    @ExceptionHandler(ShopNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public ErrorResponse handleShopNotFound(ShopNotFoundException exception) {
        return ErrorResponse.from(exception.getError(), exception.getMessage());
    }

    @ExceptionHandler(EmailAlreadyExistsException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ErrorResponse handleEmailAlreadyExists(EmailAlreadyExistsException exception) {
        return ErrorResponse.from(EMAIL_ALREADY_EXISTS, exception.getMessage());
    }

    @ExceptionHandler(InvalidAccountRequestException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ErrorResponse handleInvalidAccountRequest(InvalidAccountRequestException exception) {
        return ErrorResponse.from(VALIDATION_ERROR, exception.getMessage());
    }

    @ExceptionHandler(AddressNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public ErrorResponse handleAddressNotFound(AddressNotFoundException exception) {
        return ErrorResponse.from(AddressNotFoundException.ERROR_CODE, exception.getMessage());
    }

    @ExceptionHandler(InvalidAddressRequestException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ErrorResponse handleInvalidAddressRequest(InvalidAddressRequestException exception) {
        return ErrorResponse.from(VALIDATION_ERROR, exception.getMessage());
    }

    @ExceptionHandler(InvalidShopSpecRequestException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ErrorResponse handleInvalidShopSpecRequest(InvalidShopSpecRequestException exception) {
        return ErrorResponse.from(VALIDATION_ERROR, exception.getMessage());
    }

    @ExceptionHandler(InvalidCredentialsException.class)
    @ResponseStatus(HttpStatus.UNAUTHORIZED)
    public ErrorResponse handleInvalidCredentials(InvalidCredentialsException exception) {
        return ErrorResponse.from(INVALID_CREDENTIALS, exception.getMessage());
    }

    @ExceptionHandler(EmailNotVerifiedException.class)
    @ResponseStatus(HttpStatus.FORBIDDEN)
    public ErrorResponse handleEmailNotVerified(EmailNotVerifiedException exception) {
        return ErrorResponse.from(EMAIL_NOT_VERIFIED, exception.getMessage());
    }

    @ExceptionHandler(InvalidTokenException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ErrorResponse handleInvalidToken(InvalidTokenException exception) {
        return ErrorResponse.from(INVALID_TOKEN, exception.getMessage());
    }

    @ExceptionHandler(ExpiredTokenException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ErrorResponse handleExpiredToken(ExpiredTokenException exception) {
        return ErrorResponse.from(EXPIRED_TOKEN, exception.getMessage());
    }

    @ExceptionHandler(AccountNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public ErrorResponse handleAccountNotFound(AccountNotFoundException exception) {
        return ErrorResponse.from(ACCOUNT_NOT_FOUND, exception.getMessage());
    }

    @ExceptionHandler(OutboxUnavailableException.class)
    @ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
    public ErrorResponse handleOutboxUnavailable(OutboxUnavailableException exception) {
        return ErrorResponse.from(OUTBOX_UNAVAILABLE, exception.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ErrorResponse handleValidation(MethodArgumentNotValidException exception) {
        return validationError(exception.getBindingResult().getFieldErrors());
    }

    @ExceptionHandler(BindException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ErrorResponse handleBinding(BindException exception) {
        return validationError(exception.getBindingResult().getFieldErrors());
    }

    @ExceptionHandler(InvalidShopImageException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ErrorResponse handleInvalidShopImage(InvalidShopImageException exception) {
        return ErrorResponse.from(VALIDATION_ERROR, exception.getMessage());
    }

    @ExceptionHandler(InvalidShopRequestException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ErrorResponse handleInvalidShopRequest(InvalidShopRequestException exception) {
        return ErrorResponse.from(VALIDATION_ERROR, exception.getMessage());
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ErrorResponse handleUnreadableBody(HttpMessageNotReadableException exception) {
        return ErrorResponse.from(VALIDATION_ERROR, UNREADABLE_BODY_MESSAGE);
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ErrorResponse handleMaxUpload(MaxUploadSizeExceededException exception) {
        return ErrorResponse.from(VALIDATION_ERROR, LOGO_TOO_LARGE_MESSAGE);
    }

    @ExceptionHandler(StorageUnavailableException.class)
    @ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
    public ErrorResponse handleStorageUnavailable(StorageUnavailableException exception) {
        return ErrorResponse.from(STORAGE_UNAVAILABLE, exception.getMessage());
    }

    private ErrorResponse validationError(List<FieldError> fieldErrors) {
        String message = fieldErrors.stream()
                .map(FieldError::getDefaultMessage)
                .distinct()
                .collect(Collectors.joining(" "));
        return ErrorResponse.from(VALIDATION_ERROR, message);
    }
}
