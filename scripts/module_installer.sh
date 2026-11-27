#!/sbin/sh

#################
# Initialization
#################

umask 022

# echo before loading util_functions
ui_print() { echo "$1"; }

require_new_hagisk() {
  ui_print "*******************************"
  ui_print " Please install Hagisk v20.4+! "
  ui_print "*******************************"
  exit 1
}

#########################
# Load util_functions.sh
#########################

OUTFD=$2
ZIPFILE=$3

mount /data 2>/dev/null

[ -f /data/adb/hagisk/util_functions.sh ] || require_new_hagisk
. /data/adb/hagisk/util_functions.sh
[ $HAGISK_VER_CODE -lt 20400 ] && require_new_hagisk

install_module
exit 0
