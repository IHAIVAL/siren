package androidx.compose.ui.res

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalContext

@Composable @ReadOnlyComposable
fun stringResource(id: Int): String = LocalContext.current.resources.getString(id)

@Composable @ReadOnlyComposable
fun stringResource(id: Int, vararg formatArgs: Any): String = LocalContext.current.resources.getString(id, *formatArgs)
