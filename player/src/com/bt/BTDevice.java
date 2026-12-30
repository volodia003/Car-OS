package com.bt;

import android.os.Parcel;
import android.os.Parcelable;

/**
 * Exact Parcelable mirror of com.bt.BTDevice from BC03BTService_AT+_HdLink.apk.
 * Prevents BadParcelableException when unmarshalling ACTION_GET_PAIR_DEVICE_RECORD.
 */
public class BTDevice implements Parcelable {
    public String mAddress;
    public String mName;
    public int mDeviceClass;
    public int mService;
    public boolean isPair;
    public int mPairRecordIndex;
    public String mObdPassword;

    public BTDevice() {}

    protected BTDevice(Parcel in) {
        mAddress = in.readString();
        mName = in.readString();
        mDeviceClass = in.readInt();
        mService = in.readInt();
        isPair = in.readInt() != 0;
        mPairRecordIndex = in.readInt();
        mObdPassword = in.readString();
    }

    @Override
    public int describeContents() {
        return 0;
    }

    @Override
    public void writeToParcel(Parcel dest, int flags) {
        dest.writeString(mAddress);
        dest.writeString(mName);
        dest.writeInt(mDeviceClass);
        dest.writeInt(mService);
        dest.writeInt(isPair ? 1 : 0);
        dest.writeInt(mPairRecordIndex);
        dest.writeString(mObdPassword);
    }

    public static final Creator<BTDevice> CREATOR = new Creator<BTDevice>() {
        @Override
        public BTDevice createFromParcel(Parcel in) {
            return new BTDevice(in);
        }

        @Override
        public BTDevice[] newArray(int size) {
            return new BTDevice[size];
        }
    };
}
