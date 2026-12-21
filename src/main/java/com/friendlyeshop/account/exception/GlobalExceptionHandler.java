package com.friendlyeshop.account.exception;

import com.friendlyeshop.account.model.dto.out.ErrorResponse;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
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

    static final String LOGO_TOO_LARGE_MESSAGE = "El logo no puede superar los 10 MB.";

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
