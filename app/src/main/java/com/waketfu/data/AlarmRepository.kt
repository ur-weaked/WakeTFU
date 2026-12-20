package com.waketfu.data

import kotlinx.coroutines.flow.Flow

class AlarmRepository(private val db: WakeTFUDatabase) {
    private val alarmDao = db.alarmDao()
    private val qrCodeDao = db.qrCodeDao()

    fun observeAlarms(): Flow<List<AlarmEntity>> = alarmDao.observeAll()
    fun observeQrCodes(): Flow<List<QrCodeEntity>> = qrCodeDao.observeAll()

    suspend fun getEnabledAlarms(): List<AlarmEntity> = alarmDao.getEnabled()
    suspend fun getAlarm(id: Long): AlarmEntity? = alarmDao.getById(id)
    suspend fun getQrCode(id: Long): QrCodeEntity? = qrCodeDao.getById(id)

    suspend fun saveAlarm(alarm: AlarmEntity): Long =
        if (alarm.id == 0L) {
            alarmDao.insert(alarm)
        } else {
            alarmDao.update(alarm)
            alarm.id
        }

    suspend fun deleteAlarm(alarm: AlarmEntity) = alarmDao.delete(alarm)

    suspend fun setAlarmEnabled(id: Long, enabled: Boolean) = alarmDao.setEnabled(id, enabled)

    suspend fun setSkipEpochDay(id: Long, epochDay: Long?) = alarmDao.setSkipEpochDay(id, epochDay)

    suspend fun saveQrCode(code: QrCodeEntity): Long = qrCodeDao.insert(code)

    suspend fun deleteQrCode(code: QrCodeEntity) {
        alarmDao.clearAssignedCode(code.id)
        qrCodeDao.delete(code)
    }
}
