package com.svdatcore.core.util.datasize

fun SizeUnit.asConverterConfig(
    acceptedFactors: List<SizeFactors.FactorValue> = listOf(
        factorValue
    ),
): ConvertSizeConfig {
    return ConvertSizeConfig(
        factors = factors,
        baseSize = baseSize,
        acceptedFactors = acceptedFactors
    )
}

fun ConvertSizeConfig.fixedFactor(factorValue: SizeFactors.FactorValue) = copy(
    acceptedFactors = listOf(factorValue)
)
