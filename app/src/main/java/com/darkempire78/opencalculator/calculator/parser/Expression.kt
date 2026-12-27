package com.darkempire78.opencalculator.calculator.parser

import com.darkempire78.opencalculator.calculator.syntax_error

class Expression {

    fun getCleanExpression(calculation: String, decimalSeparatorSymbol: String, groupingSeparatorSymbol: String): String {
        var cleanCalculation = replaceSymbolsFromCalculation(calculation, decimalSeparatorSymbol, groupingSeparatorSymbol)
        cleanCalculation = addMultiply(cleanCalculation)
        if (cleanCalculation.contains('√')) {
            cleanCalculation = formatSquare(cleanCalculation)
        }
        if (cleanCalculation.contains('%')) {
            cleanCalculation = getPercentString(cleanCalculation)
            cleanCalculation = cleanCalculation.replace("%", "/100")
        }
        if (cleanCalculation.contains('!')) {
            cleanCalculation = formatFactorial(cleanCalculation)
        }


        cleanCalculation = addParenthesis(cleanCalculation)

        return cleanCalculation
    }

    private fun replaceSymbolsFromCalculation(calculation: String, decimalSeparatorSymbol: String, groupingSeparatorSymbol: String): String {
        var calculation2 = calculation.replace('×', '*')
        calculation2 = calculation2.replace('÷', '/')
        calculation2 = calculation2.replace("log₂(", "logtwo(")
        // Need open parenthesis to prevent alteration of log₂
        calculation2 = calculation2.replace("log(", "logten(")
        calculation2 = calculation2.replace("E", "*10^")
        // To avoid that "exp" is interpreted as "e", exp -> xp
        calculation2 = calculation2.replace("exp", "xp")
        // To avoid missmatch with cos, sin, tan -> arcco, arcsi, arcta
        calculation2 = calculation2.replace("cos⁻¹", "arcco")
        calculation2 = calculation2.replace("sin⁻¹", "arcsi")
        calculation2 = calculation2.replace("tan⁻¹", "arcta")
        calculation2 = calculation2.replace(groupingSeparatorSymbol, "")
        calculation2 = calculation2.replace(decimalSeparatorSymbol, ".")
        return calculation2
    }

    /* Transform any calculation string containing %
     * to respect the user friend (non-mathematical) way (see issue #35)
     */
    private fun getPercentString(calculation: String): String {
        var result = calculation
        // Transform the first remaining percentage on each iteration. Every
        // transformation removes one '%' character, so this always terminates.
        while (result.contains('%')) {
            val percentPos = result.indexOf('%')
            if (percentPos == 0) {
                result = "/100" + result.substring(1)
                continue
            }

            val operandStart = findOperandStart(result, percentPos)
            val scopeStart = findScopeStart(result, percentPos)
            val operatorPos = operandStart - 1
            val suffix = result.substring(percentPos + 1)

            if (operatorPos < scopeStart || operatorPos < 0) {
                result = result.substring(0, percentPos) + "/100" + suffix
                continue
            }

            val operator = result[operatorPos]
            if (operator !in "+-*/") {
                result = result.substring(0, percentPos) + "/100" + suffix
                continue
            }

            val isUnaryOperator = (operator == '+' || operator == '-') &&
                (operatorPos == scopeStart || result[operatorPos - 1] in "+-*/^(")
            if (isUnaryOperator) {
                result = result.substring(0, percentPos) + "/100" + suffix
                continue
            }

            val operand = result.substring(operandStart, percentPos)
            result = when (operator) {
                '*' -> {
                    result.substring(0, percentPos) + "/100" + suffix
                }
                '/' -> {
                    // Fixes 900/10% -> 900/(10/100), not 900/10/100 which evaluates differently.
                    result.substring(0, operandStart) + "(" + operand + "/100)" + suffix
                }
                else -> {
                    // For + and - the percentage is relative to the left operand:
                    // X + Y% -> (X) + (X) * (Y) / 100
                    val leftStart = scopeStart
                    val left = result.substring(leftStart, operatorPos)
                    if (left.isBlank()) {
                        result.substring(0, percentPos) + "/100" + suffix
                    } else {
                        result.substring(0, leftStart) +
                            "(" + left + ")" + operator + "(" + left + ")*(" + operand + ")/100" +
                            suffix
                    }
                }
            }
        }
        return result
    }

    /**
     * Returns the start index of the operand immediately before [percentPos].
     * Operands can include numbers, constants, postfix '!' and parenthesized
     * groups (including function calls such as sin(30)).
     */
    private fun findOperandStart(calculation: String, percentPos: Int): Int {
        var i = percentPos - 1
        while (i >= 0) {
            val c = calculation[i]
            when {
                c == ')' -> {
                    var depth = 0
                    var j = i
                    var matchingOpen = -1
                    while (j >= 0) {
                        if (calculation[j] == ')') {
                            depth++
                        } else if (calculation[j] == '(') {
                            depth--
                            if (depth == 0) {
                                matchingOpen = j
                                break
                            }
                        }
                        j--
                    }
                    if (matchingOpen < 0) return i + 1
                    i = matchingOpen - 1
                }
                c.isLetterOrDigit() || c == '.' || c == '!' || c == 'π' -> i--
                else -> break
            }
        }
        return i + 1
    }

    /**
     * Returns the start of the parenthesis scope containing [position].
     */
    private fun findScopeStart(calculation: String, position: Int): Int {
        val openParentheses = ArrayList<Int>()
        for (i in 0 until position) {
            when (calculation[i]) {
                '(' -> openParentheses.add(i)
                ')' -> if (openParentheses.isNotEmpty()) {
                    openParentheses.removeAt(openParentheses.size - 1)
                }
            }
        }
        return if (openParentheses.isEmpty()) 0 else openParentheses.last() + 1
    }

    fun addParenthesis(calculation: String): String {
        // Add ")" which lack
        var cleanCalculation = calculation
        var openParentheses = 0
        var closeParentheses = 0

        for (i in calculation.indices) {
            if (calculation[i] == '(') {
                openParentheses += 1
            }
            if (calculation[i] == ')') {
                closeParentheses += 1
            }
        }
        if (closeParentheses < openParentheses) {
            for (i in 0 until openParentheses - closeParentheses) {
                cleanCalculation += ')'
            }
        }
        // Trigger syntax error if missing '('
        if (closeParentheses > openParentheses) {
            syntax_error = true
        }

        return cleanCalculation
    }

    private fun addMultiply(calculation: String): String {
        // Add "*" which lack
        var cleanCalculation = calculation
        var cleanCalculationLength = cleanCalculation.length
        var i = 0
        while (i < cleanCalculationLength) {

            if (cleanCalculation[i] == '(') {
                if (i != 0 && (cleanCalculation[i-1] in ".e0123456789)")) {
                    cleanCalculation = cleanCalculation.addCharAtIndex('*', i)
                    cleanCalculationLength ++
                }
            } else if (cleanCalculation[i] == ')') {
                if (i+1 < cleanCalculation.length && (cleanCalculation[i+1] in "0123456789(.")) {
                    cleanCalculation = cleanCalculation.addCharAtIndex('*', i+1)
                    cleanCalculationLength ++
                }
            } else if (cleanCalculation[i] == '!') {
                if (i+1 < cleanCalculation.length && (cleanCalculation[i+1] in "0123456789π(")) {
                    cleanCalculation = cleanCalculation.addCharAtIndex('*', i+1)
                    cleanCalculationLength ++
                }
            } else if (cleanCalculation[i] == '%') {
                if (i+1 < cleanCalculation.length && (cleanCalculation[i+1] in "0123456789π(")) {
                    cleanCalculation = cleanCalculation.addCharAtIndex('*', i+1)
                    cleanCalculationLength ++
                }
            } else if (i-1 >= 0 && cleanCalculation[i] == '√') {
                if (cleanCalculation[i-1] !in "+-/*(") {
                    cleanCalculation = cleanCalculation.addCharAtIndex('*', i)
                    cleanCalculationLength ++
                }
            } else if (cleanCalculation[i] == 'π') {
                if (i+1 < cleanCalculation.length && (cleanCalculation[i+1] in "0123456789(")) {
                    cleanCalculation = cleanCalculation.addCharAtIndex('*', i+1)
                    cleanCalculationLength ++
                }
                if (i-1 >= 0 && (cleanCalculation[i-1] in ".%πe0123456789)")) {
                    cleanCalculation = cleanCalculation.addCharAtIndex('*', i)
                    cleanCalculationLength ++
                }
            } else if (cleanCalculation[i] == 'e') {
                if (i+1 < cleanCalculation.length && (cleanCalculation[i+1] in "π0123456789(")) {
                    cleanCalculation = cleanCalculation.addCharAtIndex('*', i+1)
                    cleanCalculationLength ++
                }
                if (i-1 >= 0 && (cleanCalculation[i-1] in ".%πe0123456789)")) {
                    cleanCalculation = cleanCalculation.addCharAtIndex('*', i)
                    cleanCalculationLength ++
                }
            } else {
                if (i+1<cleanCalculation.length) {
                    val functionsList = listOf("arcco", "arcsi", "arcta", "cos", "sin", "tan", "ln", "log", "xp")
                    for (function in functionsList) {
                        val text = cleanCalculation.subSequence(0, i+1).toString()
                        if (text.endsWith(function) && text.length != function.length) {
                            if (text[text.length - function.length - 1] !in "+-/*(^") {
                                cleanCalculation = cleanCalculation.subSequence(0, i - function.length + 1).toString() +
                                        "*" + function + cleanCalculation.subSequence(i+1, cleanCalculation.length).toString()
                                cleanCalculationLength ++
                                break
                            }
                        }
                    }
                }
            }
            i ++
        }
        return cleanCalculation
    }

    private fun formatSquare(calculation: String): String {
        // Replace √5 by sqrt(5)
        var cleanCalculation = calculation
        var parenthesisOpened = 0

        var i = 0
        while (i < cleanCalculation.length) {
            if (i < cleanCalculation.length - 1) {
                if (parenthesisOpened > 0) {
                    if (cleanCalculation[i+1] in "(*-/+^") {
                        cleanCalculation = cleanCalculation.addCharAtIndex(')', i+1)
                        parenthesisOpened -= 1
                    }
                }
                if (cleanCalculation[i] == '√' && cleanCalculation[i+1] != '(') {
                    cleanCalculation = cleanCalculation.addCharAtIndex('(', i+1)
                    parenthesisOpened += 1
                }
            }
            i++
        }
        cleanCalculation = cleanCalculation.replace("√", "sqrt")
        return cleanCalculation
    }

    private fun formatFactorial(calculation: String): String {
        var i = calculation.length - 1

        // Return error if the calculation is "!"
        if (i == 0) {
            syntax_error = true
            return ""
        } else {
            var cleanCalculation = calculation

            // Replace 5! by factorial(5)
            while (i > 0) {
                var parenthesisOpened = 0
                // If the current character is "!"
                if (cleanCalculation[i] == '!') {
                    // If the previous character is a parenthesis
                    if (cleanCalculation[i-1] == ')') {
                        // Remove the "!"
                        cleanCalculation = cleanCalculation.substring(0, i) + cleanCalculation.substring(i+1)

                        var j = i
                        while (j > 0) {
                            if (cleanCalculation[j-1] in "*/+^" && parenthesisOpened == 0) {
                                break
                            }
                            // If the previous character isn't a parenthesis
                            if (cleanCalculation[j-1] != ')') {
                                // Count open parentheses
                                if (cleanCalculation[j] == ')') parenthesisOpened +=1
                                else if (cleanCalculation[j-1] == '(') parenthesisOpened -= 1

                                // If there are no open parentheses, add an F in front of the 1st parenthesis
                                if (parenthesisOpened == 0) {
                                    cleanCalculation = cleanCalculation.addCharAtIndex('F', j-1)
                                    break
                                }
                            }

                            // Decrement i on each run
                            j--
                        }
                    } else {
                        // If the previous character is not a parenthesis, add one
                        cleanCalculation = cleanCalculation.substring(0, i) + ')' + cleanCalculation.substring(i + 1)

                        // Store i in a temporary variable
                        val tmp = i

                        // Run until the previous character is a symbol or parenthesis
                        while (i > 0 && cleanCalculation[i-1] !in "()*-/+^") {
                            // Count open parentheses
                            if (cleanCalculation[i] == ')') parenthesisOpened +=1
                            else if (cleanCalculation[i] == '(') parenthesisOpened -= 1

                            while (i > 1 && (cleanCalculation[i-1].isDigit() || cleanCalculation[i-1] == '.') && cleanCalculation[i-2] !in "()*-/+^") i--
                            // If there is only one parenthesis open, close it and add an F in front of it
                            if (parenthesisOpened == 1) {
                                cleanCalculation = cleanCalculation.addCharAtIndex('(', i-1)
                                cleanCalculation = cleanCalculation.addCharAtIndex('F', i-1)
                            }

                            // Decrement i on each run
                            i--
                        }

                        // Restore i from the temporary variable
                        i = tmp
                    }
                }
                // Decrement i on each run
                i--
            }

            // Replace "F" with "factorial"
            cleanCalculation = cleanCalculation.replace("F", "factorial")

            // Return the final result, so it can be calculated
            return cleanCalculation
        }
    }

    private fun String.addCharAtIndex(char: Char, index: Int) =
        StringBuilder(this).apply { insert(index, char) }.toString()

}
