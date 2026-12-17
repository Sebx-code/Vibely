package com.sebxcode.vibely.ui

enum class Destination(val fr: String) {
    Feed("Accueil"), Discovery("Découverte"), Explore("Explorer"), Create("Créer"), Circles("Cercles"), Messages("Messages"), Profile("Profil")
}

/** Gregorian date validation and 18–35 eligibility, without platform date APIs. */
fun isEligibleBirthDate(value: String, todayEpochDays: Long): Boolean {
    val parts=value.split('-').map {it.toIntOrNull() ?: return false}
    if(parts.size!=3) return false
    val (year,month,day)=parts
    if(year !in 1900..9999 || month !in 1..12) return false
    fun leap(y: Int)=y%4==0 && (y%100!=0 || y%400==0)
    val lengths=listOf(31,if(leap(year)) 29 else 28,31,30,31,30,31,31,30,31,30,31)
    if(day !in 1..lengths[month-1]) return false
    // A leap-day birthday reaches adulthood on March 1 in a non-leap year.
    return epochDays(year+18,month,day)<=todayEpochDays && todayEpochDays<epochDays(year+36,month,day)
}
fun epochDays(year: Int, month: Int, day: Int): Long {
    val y=year-if(month<=2) 1 else 0
    val era=y/400; val yoe=y-era*400
    val doy=(153*(month+if(month>2) -3 else 9)+2)/5+day-1
    return (era*146097+yoe*365+yoe/4-yoe/100+doy-719468).toLong()
}
