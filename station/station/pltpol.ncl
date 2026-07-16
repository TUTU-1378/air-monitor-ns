load "$NCARG_ROOT/lib/ncarg/nclscripts/csm/gsn_csm.ncl"
load "$NCARG_ROOT/lib/ncarg/nclscripts/csm/gsn_code.ncl"
load "$NCARG_ROOT/lib/ncarg/nclscripts/wrf/WRFUserARW.ncl"
load "$NCARG_ROOT/lib/ncarg/nclscripts/csm/contributed.ncl"
;load "$NCARG_ROOT/lib/ncarg/nclscripts/shapefile_utils.ncl"
load "shapefile_utils.ncl"
load "myres.ncl"
begin

;==============================================
  nx = 481
  ny = 481
  olon = new(nx,float)
  olat = new(ny,float)

  do rr = 0,ny-1
   olat(rr) = 22.5+0.0025*rr
  end do
  do cc = 0,nx-1
   olon(cc) = 112.3+0.0025*cc
  end do

  olon!0          = "lon"
  olon@long_name  = "lon"
  olon@units      = "degrees-east"
  olon&lon        = olon
  olat!0          = "lat"
  olat@long_name  = "lat"
  olat@units      = "degrees_north"
  olat&lat        = olat

;========================================
  datadir = getenv("DATADIR")
  picdir = getenv("PICDIR")
  ymdh = getenv("YMDH")
  ii = toint(getenv("II"))
 
  filename = systemfunc("ls "+datadir+"/air"+ymdh+"0000.csv")
  
  cfile = ii+1
  pdata = asciiread(filename,-1,"string")
  code = str_get_field(pdata(1::), 1,",")
  lat = stringtofloat(str_get_field(pdata(1::), 4,","))
  lon = stringtofloat(str_get_field(pdata(1::), 3,","))
  co   = stringtofloat(str_get_field(pdata(1::), 5,","))
  no2 = stringtofloat(str_get_field(pdata(1::), 6,","))
  o3 = stringtofloat(str_get_field(pdata(1::), 7,","))
  pm10 = stringtofloat(str_get_field(pdata(1::),9,","))
  pm25 = stringtofloat(str_get_field(pdata(1::),10,","))
  so2 = stringtofloat(str_get_field(pdata(1::),11,","))


  len = dimsizes(lat)
 ;=====================================================================
  species_name=(/"co","so2","no2","o3","pm25","pm10"/)
  nsp = dimsizes(species_name)

;  pm25@_FillValue = -999.
  rscan = (/1.0,0.5,0.2/)

 do ispe = 0,nsp-1
      if (ispe.eq.0) then
           tf2 = (/co/)
           map_res@tiMainString  = "~F21~Observed Hourly CO [mg/m~S~3~N~]"
           tf_res@cnLevels = CO_hourly_levels
       end if
       if (ispe.eq.1) then
           tf2 = (/so2/)
           map_res@tiMainString  = "~F21~Observed Hourly SO2 [~F33~m~F21~g/m~S~3~N~]"
           tf_res@cnLevels = SO2_hourly_levels
       end if
       if (ispe.eq.2) then
           tf2 = (/no2/)
           map_res@tiMainString  = "~F21~Observed Hourly NO2 [~F33~m~F21~g/m~S~3~N~]"
           tf_res@cnLevels = NO2_hourly_levels
       end if
       if (ispe.eq.3) then
           tf2 =(/o3/)
           map_res@tiMainString  = "~F21~Observed Hourly O3 [~F33~m~F21~g/m~S~3~N~]"
           tf_res@cnLevels = O3_hourly_levels
          end if
       if (ispe.eq.4) then
           tf2 = (/pm25/)
           map_res@tiMainString  = "~F21~Observed Hourly PM2.5 [~F33~m~F21~g/m~S~3~N~]"
           tf_res@cnLevels = PM25_hourly_levels
       end if
       if (ispe.eq.5) then
           tf2 = (/pm10/)
           map_res@tiMainString  = "~F21~Observed Hourly PM10 [~F33~m~F21~g/m~S~3~N~]"
           tf_res@cnLevels = PM10_hourly_levels
       end if

       tf2@_FillValue = -999.
       if ( all(ismissing(tf2)) ) then
        print("no valid data "+ispe)
        delete(tf_res@cnLevels)
       else
       
       system("mkdir -p "+picdir+"/"+species_name(ispe))
       if ( cfile .lt. 10 ) then
       wks = gsn_open_wks("png",picdir+"/"+species_name(ispe)+"/srf-0"+cfile)
       else
       wks = gsn_open_wks("png",picdir+"/"+species_name(ispe)+"/srf-"+cfile)
       end if 
       gsn_define_colormap(wks, "standard")

       data = new((/ny,nx/),float) 
       data = obj_anal_ic_deprecated(lon,lat,tf2,olon,olat,rscan, False)  
       opt = True
       shp_filename1="/home/model/AQM/sdata/shp/GD/FS.shp"
       data_mask = shapefile_mask_data(data,shp_filename1,opt)
 
       ctime = ymdh 
       map_res@gsnRightString       = ctime 
       
       map = gsn_csm_map(wks,map_res)
       contour = gsn_csm_contour(wks,data_mask,tf_res)
       
      pres = True
      pres@gsLineColor = "navyblue"
      pres@gsLineThicknessF = 2.
      poly = gsn_add_shapefile_polylines(wks, map,"/home/model/AQM/sdata/shp/FS_ZJ_WGS84/FS_ZJ_WGS84.shp",pres)
    
   
      overlay(map,contour) 
      draw(map) 
      print("draw uv")

     frame(wks) 
     delete(wks)
     delete(data)
     delete(data_mask)
     delete(map)
     delete(tf_res@cnLevels) 
    end if
  end do


end
