package com.majidkabir.stromplus.data

import com.majidkabir.stromplus.core.Car
import com.majidkabir.stromplus.core.ChargeSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Your cars and which car each detected charge belongs to. With sample data: one sample car, nothing saved. */
class Garage(private val settings: Settings, private val scope: CoroutineScope, demo: StateFlow<Boolean>) {
    private val isDemo = demo
    private val demoCars = MutableStateFlow(listOf(Car.demo()))
    private val demoAssignments = MutableStateFlow(emptyMap<Int, String>())

    val cars: StateFlow<List<Car>> = combine(demo, settings.cars, demoCars) { d, saved, sample -> if (d) sample else saved }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())
    val assignments: StateFlow<Map<Int, String>> = combine(demo, settings.assignments, demoAssignments) { d, saved, sample -> if (d) sample else saved }
        .stateIn(scope, SharingStarted.Eagerly, emptyMap())
    val petrol: StateFlow<Pair<Double, Double>> = combine(settings.petrolPrice, settings.petrolLitres) { p, l -> p to l }
        .stateIn(scope, SharingStarted.Eagerly, 17.0 to 6.0)

    /** The sample car, set directly (for pictures with sample data). */
    fun sample(car: Car) { demoCars.value = listOf(car) }

    fun update(car: Car) = edit { list -> if (list.any { it.id == car.id }) list.map { if (it.id == car.id) car else it } else list + car }

    fun remove(car: Car) {
        edit { list -> list.filter { it.id != car.id } }
        assign { m -> m.filterValues { it != car.id } }
    }

    fun assign(session: ChargeSession, car: Car) = assign { it + (session.start to car.id) }

    /** The car a charge belongs to: the one it was assigned to, else the first car. */
    fun carFor(session: ChargeSession): String? {
        val list = cars.value
        return assignments.value[session.start]?.takeIf { id -> list.any { it.id == id } } ?: list.firstOrNull()?.id
    }

    fun setPetrol(price: Double, litres: Double) = scope.launch { settings.setPetrol(price, litres) }

    private fun edit(change: (List<Car>) -> List<Car>) {
        if (isDemo.value) demoCars.update(change)
        else scope.launch { settings.saveCars(change(settings.cars.first())) }
    }

    private fun assign(change: (Map<Int, String>) -> Map<Int, String>) {
        if (isDemo.value) demoAssignments.update(change)
        else scope.launch { settings.saveAssignments(change(settings.assignments.first())) }
    }
}

