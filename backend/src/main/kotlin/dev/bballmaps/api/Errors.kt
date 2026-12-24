package dev.bballmaps.api

import dev.bballmaps.auth.UserError
import graphql.ExceptionWhileDataFetching
import graphql.execution.DataFetcherExceptionHandler
import graphql.execution.DataFetcherExceptionHandlerParameters
import graphql.execution.DataFetcherExceptionHandlerResult
import org.slf4j.LoggerFactory
import java.lang.reflect.InvocationTargetException
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CompletionException

/** Shows callers the message of a [UserError]; anything else is logged and hidden, as it may hold SQL or hosts. */
class ErrorHandler : DataFetcherExceptionHandler {
    private val log = LoggerFactory.getLogger(ErrorHandler::class.java)

    override fun handleException(params: DataFetcherExceptionHandlerParameters): CompletableFuture<DataFetcherExceptionHandlerResult> {
        val shown = visible(params.exception)
        if (shown !== params.exception.root()) log.error("${params.path} failed", params.exception.root())
        // the app strips the "Exception while fetching data (/path) : " this puts in front of the message
        val error = ExceptionWhileDataFetching(params.path, shown, params.sourceLocation)
        return CompletableFuture.completedFuture(DataFetcherExceptionHandlerResult.newResult(error).build())
    }

    companion object {
        fun visible(e: Throwable): Throwable =
            e.root().takeIf { it is UserError } ?: UserError("Something went wrong on the server. Try again.")

        private fun Throwable.root(): Throwable {
            var e = this
            while (e is CompletionException || e is InvocationTargetException) e = e.cause ?: return e
            return e
        }
    }
}
