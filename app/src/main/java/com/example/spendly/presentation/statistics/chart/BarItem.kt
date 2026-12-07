package com.example.spendly.presentation.statistics.chart

data class BarItem(
    val label: String,
    val value: Float,
    val isHighlighted: Boolean = false,
    val tooltipText: String? = null,
)
