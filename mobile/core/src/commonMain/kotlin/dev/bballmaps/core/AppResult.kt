package dev.bballmaps.core

/** Why an operation failed, in words the app can show as they are. */
sealed interface AppError {
    val message: String

    /** The server could not be reached at all. */
    data class Network(override val message: String) : AppError

    /** The server answered with an error. */
    data class Server(override val message: String) : AppError

    /** The server answered, but the thing asked for doesn't exist. */
    data class NotFound(override val message: String) : AppError
}

/** The outcome of an operation that can fail: a value, or an [AppError]. */
sealed interface AppResult<out T> {
    data class Success<T>(val value: T) : AppResult<T>
    data class Failure(val error: AppError) : AppResult<Nothing>
}

fun <T> AppResult<T>.getOrNull(): T? = (this as? AppResult.Success)?.value

fun <T> AppResult<T>.errorOrNull(): AppError? = (this as? AppResult.Failure)?.error

inline fun <T, R> AppResult<T>.map(transform: (T) -> R): AppResult<R> = when (this) {
    is AppResult.Success -> AppResult.Success(transform(value))
    is AppResult.Failure -> this
}

inline fun <T, R> AppResult<T>.fold(onSuccess: (T) -> R, onFailure: (AppError) -> R): R = when (this) {
    is AppResult.Success -> onSuccess(value)
    is AppResult.Failure -> onFailure(error)
}
