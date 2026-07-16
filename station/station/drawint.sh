#!/bin/bash
set -eu

## ImageMagick

ymdh=$1
ymd=${ymdh:0:8}
year=${ymdh:0:4}
month=${ymdh:4:2}
day=${ymdh:6:2}
ii=${ymdh:8:2}

data_dir=/public/TRASFER/Obsdata/${ymd}
pic_dir=/public/PIC/INTstn/${year}/${month}/${day}

DATADIR=${data_dir} PICDIR=${pic_dir} \
YMDH=${ymdh} II=${ii} \
ncl -n pltstn_int.ncl

#for spe in {co,no2,o3,so2,pm25,pm10} ; do
#    {
#      cd $pic_dir/$spe
#      rm -f *.gif
#      for pp in *.png ; do
#         convert -trim +repage $pp $(basename $pp .png).gif
#         rm $pp
#      done
#    } &
#done

