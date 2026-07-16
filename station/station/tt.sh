#!/bin/bash
source ~/.bashrc
symd=20250115
eymd=20250115
ymd=${symd}
while [ $ymd -le $eymd ];do
for((ii=6;ii<7;ii++));do
ymdh=`date -d "$ymd + $ii hour" +%Y%m%d%H`
echo $ymdh
cd /home/model/AQM/macros/draw/station
./plot_stn.sh  ${ymdh}
done
ymd=`date -d "$ymd + 1 day" +%Y%m%d`
done
