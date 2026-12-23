package com.swaploop.common;

import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;

@RestControllerAdvice
class Errors {
    @ExceptionHandler(org.springframework.web.HttpRequestMethodNotSupportedException.class)
    ResponseEntity<?> method(org.springframework.web.HttpRequestMethodNotSupportedException e) {
        return ResponseEntity.status(405).headers(e.getHeaders())
                .body(Api.error("METHOD_NOT_ALLOWED", "请求方法不支持"));
    }

    @ExceptionHandler(Problem.class)
    ResponseEntity<?> problem(Problem e) {
        return ResponseEntity.status(e.status).body(Api.error(e.code, e.getMessage()));
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    ResponseEntity<?> tooLarge() {
        return ResponseEntity.status(413).body(Api.error("FILE_TOO_LARGE", "图片不能超过 5 MiB"));
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    ResponseEntity<?> unsupported() {
        return ResponseEntity.status(415).body(Api.error("UNSUPPORTED_MEDIA_TYPE", "请求格式不支持"));
    }

    @ExceptionHandler({MultipartException.class, MissingServletRequestPartException.class,
            MissingServletRequestParameterException.class, HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class,
            org.springframework.web.bind.MethodArgumentNotValidException.class})
    ResponseEntity<?> invalid() {
        return ResponseEntity.badRequest().body(Api.error("INVALID_ARGUMENT", "请检查请求参数"));
    }

    @ExceptionHandler(NoResourceFoundException.class)
    ResponseEntity<?> missing() {
        return ResponseEntity.status(404).body(Api.error("NOT_FOUND", "资源不存在"));
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<?> unexpected(Exception e) {
        org.slf4j.LoggerFactory.getLogger(Errors.class).error("Request failed: {}", e.getClass().getName());
        return ResponseEntity.internalServerError().body(Api.error("INTERNAL_ERROR", "服务暂时不可用"));
    }
}
