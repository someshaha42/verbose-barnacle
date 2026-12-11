package app.absentmotion.i18n

import android.content.Context
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes

object AppText {
    private var context: Context? = null

    fun install(context: Context) {
        this.context = context.applicationContext
    }

    fun get(@StringRes id: Int, vararg args: Any): String =
        context?.let { resolve(it, id, args) } ?: "[$id]"

    internal fun format(context: Context, value: Any): Any =
        if (value is UiText) value.resolve(context) else value

    internal fun resolve(value: UiText): String =
        context?.let(value::resolve) ?: value.fallback()

    private fun resolve(context: Context, @StringRes id: Int, args: Array<out Any>): String {
        val formatted = args.map { format(context, it) }.toTypedArray()
        return context.getString(id, *formatted)
    }
}

data class UiText(
    @StringRes private val id: Int = 0,
    private val quantity: Int? = null,
    private val args: List<Any> = emptyList(),
    private val raw: String? = null,
) {
    fun resolve(context: Context): String {
        if (raw != null) return raw
        val formatted = args.map { AppText.format(context, it) }.toTypedArray()
        return if (quantity != null) context.resources.getQuantityString(id, quantity, *formatted)
        else context.getString(id, *formatted)
    }

    fun text(): String = AppText.resolve(this)

    override fun toString(): String = AppText.resolve(this)

    internal fun fallback(): String =
        raw ?: id.takeIf { it != 0 }?.let { "[$it]" } ?: ""

    companion object {
        fun plural(@PluralsRes id: Int, quantity: Int, vararg args: Any): UiText =
            UiText(id = id, quantity = quantity, args = args.toList())
    }
}

fun txt(@StringRes id: Int, vararg args: Any): UiText =
    UiText(id = id, args = args.toList())
