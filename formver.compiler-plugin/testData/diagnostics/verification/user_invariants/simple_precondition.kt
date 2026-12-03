// FULL_JDK
import org.jetbrains.kotlin.formver.plugin.NeverConvert
import org.jetbrains.kotlin.formver.plugin.AlwaysVerify
import org.jetbrains.kotlin.formver.plugin.verify
import org.jetbrains.kotlin.formver.plugin.preconditions
import org.jetbrains.kotlin.formver.plugin.exists

@AlwaysVerify
fun <!VIPER_TEXT!>test<!>(idx: Int) {
    preconditions {
        0 <= idx
        idx < 3
    }
    verify(0 <= idx, idx < 3, idx != 100)
    verify("aaa"[idx] == 'a')
}


@AlwaysVerify
@Suppress("NOTHING_TO_INLINE")
inline fun <!VIPER_TEXT!>inlineWithSpecification<!>(bool: Boolean) {
    preconditions {
        true
        bool
    }
}

// Higher-order calls in preconditions are outside the verifier's scope here.
@NeverConvert
fun nestedCallback(bool: Boolean, predicate: (() -> Boolean) -> Boolean) {
    preconditions {
        bool
        predicate {
            <!UNUSED_EXPRESSION!>false<!>
            bool
        }
        exists<Int> {
            bool
            it == 0
        }
    }
    preconditions { <!UNUSED_EXPRESSION!>bool<!> }
}

@AlwaysVerify
fun <!VIPER_TEXT!>good_call<!>() {
    test(2)

    // TODO: come up with a proper design for inlining functions with specifications
    // Currently the precondition is not checked
    inlineWithSpecification(true)
    inlineWithSpecification(false)
}
