package com.echopod.presentation.feature.home

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.echopod.R
import com.echopod.core.designsystem.component.ButtonVariant
import com.echopod.core.designsystem.component.EchoPodButton
import com.echopod.presentation.feature.common.TopLevelPlaceholder

/**
 * 首页 —— 一级页面（占位）。
 *
 * 当前只用于验证导航外壳的切换与状态保留；
 * 真实内容实现时，按 MVVM 增加 HomeViewModel + HomeUiState，本函数改为接收 state 与事件回调。
 */
@Composable
fun HomeScreen(
    showImportButton: Boolean,
    modifier: Modifier = Modifier,
    onImportClick: () -> Unit,
    horizontalPadding: Dp = 16.dp,
    bottomExtraPadding: Dp = 0.dp,
) {
    TopLevelPlaceholder(
        title = stringResource(R.string.nav_home),
        horizontalPadding = horizontalPadding,
        bottomExtraPadding = bottomExtraPadding,
        titleAction = if (showImportButton) {
            {
                EchoPodButton(
                    text = stringResource(R.string.action_import),
                    onClick = onImportClick,
                    variant = ButtonVariant.Ink,
                    leadingIcon = R.drawable.ic_add,
                )
            }
        } else {
            null
        },
        modifier = modifier,
    )
}