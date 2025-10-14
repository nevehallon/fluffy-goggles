/*
 * Copyright 2018 Google LLC All Rights Reserved.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.ginkage.wearmouse.sensors

import java.util.Locale

/**
 * Simple 3D vector class with a string representation and some math operations.
 */
internal class Vector {
    var x: Double = 0.0
    var y: Double = 0.0
    var z: Double = 0.0

    init {
        reset()
    }

    fun set(s: String): Vector {
        val values: Array<String?> =
            s.split(",".toRegex()).dropLastWhile { it.isEmpty() }.toTypedArray()
        set(
            values[0]!!.toDouble(),
            values[1]!!.toDouble(),
            values[2]!!.toDouble()
        )
        return this
    }

    fun reset() {
        set(0.0, 0.0, 0.0)
    }

    fun set(x: Double, y: Double, z: Double): Vector {
        this.x = x
        this.y = y
        this.z = z
        return this
    }

    fun set(v: Vector): Vector {
        return set(v.x, v.y, v.z)
    }

    fun add(v: Vector): Vector {
        x += v.x
        y += v.y
        z += v.z
        return this
    }

    fun subtract(v: Vector): Vector {
        x -= v.x
        y -= v.y
        z -= v.z
        return this
    }

    fun square(): Vector {
        x *= x
        y *= y
        z *= z
        return this
    }

    fun sqrt(): Vector {
        x = kotlin.math.sqrt(x)
        y = kotlin.math.sqrt(y)
        z = kotlin.math.sqrt(z)
        return this
    }

    fun multiply(a: Double): Vector {
        x *= a
        y *= a
        z *= a
        return this
    }

    fun divide(a: Double): Vector {
        x /= a
        y /= a
        z /= a
        return this
    }

    override fun toString(): String {
        return String.format(Locale.getDefault(), "%.08f,%.08f,%.08f", x, y, z)
    }
}
