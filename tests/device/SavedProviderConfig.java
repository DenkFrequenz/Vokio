package de.vokio.fixture;

import org.json.*;

/** Reads the selected account from the encrypted-vault test snapshot. */
final class SavedProviderConfig {
    static JSONObject selected(String json,boolean audio)throws JSONException {
        JSONObject config=new JSONObject(json);
        if(config.getInt("version")==1)return config.getJSONObject(audio?"speech":"format");
        String id=config.getJSONArray(audio?"speechOrder":"textOrder").getString(0);
        JSONArray accounts=config.getJSONArray("accounts");
        for(int i=0;i<accounts.length();i++){
            JSONObject account=accounts.getJSONObject(i);
            if(id.equals(account.getString("id")))return account;
        }
        throw new JSONException("Selected account is missing");
    }
}
