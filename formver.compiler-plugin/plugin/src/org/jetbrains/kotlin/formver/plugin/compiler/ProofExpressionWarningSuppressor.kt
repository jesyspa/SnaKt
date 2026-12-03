/*
 * Copyright 2010-2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.formver.plugin.compiler

import org.jetbrains.kotlin.diagnostics.DiagnosticContext
import org.jetbrains.kotlin.diagnostics.DiagnosticReporter
import org.jetbrains.kotlin.diagnostics.KtDiagnostic
import org.jetbrains.kotlin.diagnostics.KtDiagnosticWithSource
import org.jetbrains.kotlin.diagnostics.PendingDiagnosticReporter
import org.jetbrains.kotlin.fir.analysis.checkers.MppCheckerKind
import org.jetbrains.kotlin.fir.analysis.checkers.context.CheckerContext
import org.jetbrains.kotlin.fir.analysis.checkers.expression.FirFunctionCallChecker
import org.jetbrains.kotlin.fir.analysis.diagnostics.FirErrors
import org.jetbrains.kotlin.fir.declarations.FirNamedFunction
import org.jetbrains.kotlin.fir.expressions.*
import org.jetbrains.kotlin.fir.symbols.impl.FirFunctionSymbol
import org.jetbrains.kotlin.fir.types.hasResolvedType
import org.jetbrains.kotlin.fir.types.isBoolean
import org.jetbrains.kotlin.fir.types.resolvedType
import org.jetbrains.kotlin.formver.core.isFormverFunctionNamed

internal object ProofExpressionWarningSuppressor : FirFunctionCallChecker(MppCheckerKind.Common) {
    context(context: CheckerContext, reporter: DiagnosticReporter)
    override fun check(expression: FirFunctionCall) {
        val pending = reporter as? PendingDiagnosticReporter ?: return
        val callSource = expression.source ?: return
        val symbol = expression.toResolvedCallableSymbol() as? FirFunctionSymbol<*> ?: return
        if (!isProofBlockCall(expression, symbol, context)) return
        val lambda = expression.arguments.singleOrNull() as? FirAnonymousFunctionExpression ?: return
        val body = lambda.anonymousFunction.body ?: return
        val proofSources = body.statements.mapNotNullTo(mutableSetOf()) { statement ->
            (statement as? FirExpression)?.takeIf { it.hasResolvedType && it.resolvedType.isBoolean }?.source
        }
        if (proofSources.isEmpty()) return

        // Kotlin reports these at the enclosing declaration. Match the proof statements exactly,
        // and commit at the call's source so other diagnostics on its descendants stay pending.
        val suppression = object : DiagnosticContext by context {
            override fun isDiagnosticSuppressed(diagnostic: KtDiagnostic): Boolean =
                (diagnostic is KtDiagnosticWithSource && diagnostic.factory == FirErrors.UNUSED_EXPRESSION &&
                    diagnostic.element in proofSources) || context.isDiagnosticSuppressed(diagnostic)
        }
        pending.checkAndCommitReportsOn(callSource, suppression, commitEverything = false)
    }

    private fun isProofBlockCall(
        call: FirFunctionCall,
        symbol: FirFunctionSymbol<*>,
        context: CheckerContext,
    ): Boolean {
        if (symbol.isFormverFunctionNamed("forAll") || symbol.isFormverFunctionNamed("exists")) return true
        val elements = context.containingElements
        val block = elements.getOrNull(elements.lastIndex - 1) as? FirBlock ?: return false
        val owner = elements.getOrNull(elements.lastIndex - 2)
        // Contract and loop blocks are only consumed in their leading statement positions.
        val first = block.statements.firstOrNull()
        return when {
            symbol.isFormverFunctionNamed("loopInvariants") ->
                owner is FirWhileLoop && owner.block === block && first === call
            owner !is FirNamedFunction || owner.body !== block -> false
            symbol.isFormverFunctionNamed("preconditions") -> first === call
            symbol.isFormverFunctionNamed("postconditions") -> first === call ||
                (block.statements.getOrNull(1) === call &&
                    first is FirFunctionCall && first.arguments.singleOrNull() is FirAnonymousFunctionExpression &&
                    (first.toResolvedCallableSymbol() as? FirFunctionSymbol<*>)
                        ?.isFormverFunctionNamed("preconditions") == true)
            else -> false
        }
    }
}
